package com.soprag.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soprag.common.ErrorCode;
import com.soprag.config.PasswordHasher;
import com.soprag.constant.JobRoleConstant;
import com.soprag.exception.BusinessException;
import com.soprag.mapper.UserMapper;
import com.soprag.model.dto.user.UserAddRequest;
import com.soprag.model.dto.user.UserUpdateRequest;
import com.soprag.model.entity.User;
import com.soprag.model.vo.UserVO;
import com.soprag.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.io.Serializable;
import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

import static com.soprag.constant.UserConstant.ADMIN_ROLE;
import static com.soprag.constant.UserConstant.USER_INFO_CACHE_KEY;
import static com.soprag.constant.UserConstant.USER_INFO_CACHE_TTL_RANDOM_SECONDS;
import static com.soprag.constant.UserConstant.USER_INFO_CACHE_TTL_SECONDS;
import static com.soprag.constant.UserConstant.USER_LOGIN_STATE;

@Service
@Slf4j
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    @Resource
    private UserMapper userMapper;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private PasswordHasher passwordHasher;

    @Override
    public long userRegister(String userAccount, String userPassword, String checkPassword, String jobRole) {
        if (StringUtils.isAnyBlank(userAccount, userPassword, checkPassword)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "参数为空");
        }
        if (userAccount.length() < 4) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户账号过短");
        }
        if (userPassword.length() < 8 || checkPassword.length() < 8) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户密码过短");
        }
        if (!userPassword.equals(checkPassword)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "两次输入的密码不一致");
        }
        synchronized (userAccount.intern()) {
            QueryWrapper<User> queryWrapper = new QueryWrapper<>();
            queryWrapper.eq("\"userAccount\"", userAccount);
            long count = userMapper.selectCount(queryWrapper);
            if (count > 0) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "账号重复");
            }
            User user = new User();
            user.setUserAccount(userAccount);
            user.setUserPassword(passwordHasher.encode(userPassword));
            user.setUserRole("0");
            user.setJobRole(normalizeJobRole(jobRole, true));
            boolean saveResult = this.save(user);
            if (!saveResult) {
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "注册失败，数据库错误");
            }
            return user.getId();
        }
    }

    @Override
    public User userLogin(String userAccount, String userPassword, HttpServletRequest request) {
        if (StringUtils.isAnyBlank(userAccount, userPassword)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "参数为空");
        }
        if (userAccount.length() < 4) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "账号错误");
        }
        if (userPassword.length() < 8) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "密码错误");
        }
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("\"userAccount\"", userAccount);
        User user = userMapper.selectOne(queryWrapper);
        if (user == null || !passwordHasher.matches(userPassword, user.getUserPassword())) {
            log.info("user login failed, userAccount cannot match userPassword");
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户不存在或密码错误");
        }
        if (passwordHasher.needsUpgrade(user.getUserPassword())) {
            user.setUserPassword(passwordHasher.encode(userPassword));
            this.updateById(user);
        }
        cacheUser(user);
        user.setUserPassword(null);
        request.getSession().setAttribute(USER_LOGIN_STATE, user);
        return user;
    }

    @Override
    public long addUser(UserAddRequest request) {
        if (request == null || StringUtils.isAnyBlank(request.getUserAccount(), request.getUserPassword())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "参数为空");
        }
        if (request.getUserAccount().length() < 4) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户账号过短");
        }
        if (request.getUserPassword().length() < 8) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户密码过短");
        }
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("\"userAccount\"", request.getUserAccount());
        if (userMapper.selectCount(queryWrapper) > 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "账号重复");
        }
        User user = new User();
        BeanUtils.copyProperties(request, user);
        user.setUserPassword(passwordHasher.encode(request.getUserPassword()));
        if (StringUtils.isBlank(user.getUserRole())) {
            user.setUserRole("0");
        }
        applyJobRole(user, request.getUserRole(), request.getJobRole(), true);
        boolean saveResult = this.save(user);
        if (!saveResult) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "添加失败，数据库错误");
        }
        return user.getId();
    }

    @Override
    public boolean updateUser(UserUpdateRequest request) {
        if (request == null || request.getId() == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User existing = this.getById(request.getId());
        if (existing == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "用户不存在");
        }
        User user = new User();
        BeanUtils.copyProperties(request, user);
        String nextRole = StringUtils.isNotBlank(request.getUserRole()) ? request.getUserRole() : existing.getUserRole();
        applyJobRole(user, nextRole, request.getJobRole() == null ? existing.getJobRole() : request.getJobRole(), false);
        if (StringUtils.isNotBlank(request.getUserPassword())) {
            if (request.getUserPassword().length() < 8) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户密码过短");
            }
            user.setUserPassword(passwordHasher.encode(request.getUserPassword()));
        } else {
            user.setUserPassword(null);
        }
        return this.updateById(user);
    }

    @Override
    public User getLoginUser(HttpServletRequest request) {
        Object userObj = request.getSession().getAttribute(USER_LOGIN_STATE);
        User currentUser = (User) userObj;
        if (currentUser == null || currentUser.getId() == null) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }
        UserVO userVO = getUserVOById(currentUser.getId());
        if (userVO == null) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }
        User loginUser = new User();
        BeanUtils.copyProperties(userVO, loginUser);
        return loginUser;
    }

    @Override
    public boolean isAdmin(HttpServletRequest request) {
        Object userObj = request.getSession().getAttribute(USER_LOGIN_STATE);
        User user = (User) userObj;
        String userRole = user == null ? null : user.getUserRole();
        return ADMIN_ROLE.equals(userRole) || "1".equals(userRole);
    }

    @Override
    public boolean userLogout(HttpServletRequest request) {
        if (request.getSession().getAttribute(USER_LOGIN_STATE) == null) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "未登录");
        }
        request.getSession().removeAttribute(USER_LOGIN_STATE);
        return true;
    }

    @Override
    public UserVO getUserVOById(long id) {
        if (id <= 0) {
            return null;
        }
        String cacheKey = buildUserCacheKey(id);
        try {
            String cached = stringRedisTemplate.opsForValue().get(cacheKey);
            UserVO cachedUser = toUserVO(cached);
            if (cachedUser != null && cachedUser.getId() != null) {
                return cachedUser;
            }
        } catch (Exception e) {
            log.warn("read user cache failed, id={}", id, e);
        }

        User user = this.getById(id);
        if (user == null) {
            return null;
        }
        UserVO userVO = toUserVO(user);
        cacheUserVO(userVO);
        return userVO;
    }

    @Override
    public void cacheUser(User user) {
        if (user == null || user.getId() == null) {
            return;
        }
        cacheUserVO(toUserVO(user));
    }

    @Override
    public void evictUserCache(long id) {
        if (id <= 0) {
            return;
        }
        try {
            stringRedisTemplate.delete(buildUserCacheKey(id));
        } catch (Exception e) {
            log.warn("evict user cache failed, id={}", id, e);
        }
    }

    @Override
    public boolean updateById(User entity) {
        boolean result = super.updateById(entity);
        if (result && entity != null && entity.getId() != null) {
            evictUserCache(entity.getId());
        }
        return result;
    }

    @Override
    public boolean removeById(Serializable id) {
        boolean result = super.removeById(id);
        evictIfRemoved(result, id);
        return result;
    }

    @Override
    public boolean removeById(Serializable id, boolean useFill) {
        boolean result = super.removeById(id, useFill);
        evictIfRemoved(result, id);
        return result;
    }

    private void evictIfRemoved(boolean result, Serializable id) {
        if (result && id != null) {
            evictUserCache(Long.parseLong(id.toString()));
        }
    }

    private void cacheUserVO(UserVO userVO) {
        if (userVO == null || userVO.getId() == null) {
            return;
        }
        try {
            long ttlSeconds = USER_INFO_CACHE_TTL_SECONDS
                    + ThreadLocalRandom.current().nextInt(USER_INFO_CACHE_TTL_RANDOM_SECONDS + 1);
            String json = objectMapper.writeValueAsString(userVO);
            stringRedisTemplate.opsForValue().set(buildUserCacheKey(userVO.getId()), json, Duration.ofSeconds(ttlSeconds));
        } catch (Exception e) {
            log.warn("write user cache failed, id={}", userVO.getId(), e);
        }
    }

    private UserVO toUserVO(User user) {
        if (user == null) {
            return null;
        }
        UserVO userVO = new UserVO();
        BeanUtils.copyProperties(user, userVO);
        return userVO;
    }

    private UserVO toUserVO(String cached) {
        if (StringUtils.isBlank(cached)) {
            return null;
        }
        try {
            return objectMapper.readValue(cached, UserVO.class);
        } catch (Exception e) {
            log.warn("convert cached user failed", e);
            return null;
        }
    }

    private String buildUserCacheKey(long id) {
        return USER_INFO_CACHE_KEY + id;
    }

    private void applyJobRole(User user, String userRole, String jobRole, boolean requiredForUser) {
        if (isAdminRole(userRole)) {
            user.setJobRole(null);
            return;
        }
        user.setJobRole(normalizeJobRole(jobRole, requiredForUser));
    }

    private String normalizeJobRole(String jobRole, boolean required) {
        String normalized = JobRoleConstant.normalize(jobRole);
        if (normalized != null) {
            return normalized;
        }
        if (StringUtils.isBlank(jobRole) && !required) {
            return JobRoleConstant.OPERATOR;
        }
        if (StringUtils.isBlank(jobRole)) {
            return JobRoleConstant.OPERATOR;
        }
        throw new BusinessException(ErrorCode.PARAMS_ERROR, "请选择岗位");
    }

    private boolean isAdminRole(String userRole) {
        return ADMIN_ROLE.equals(userRole) || "1".equals(userRole) || "admin".equals(userRole);
    }
}
