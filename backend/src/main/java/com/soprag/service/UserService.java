package com.soprag.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.soprag.model.dto.user.UserAddRequest;
import com.soprag.model.dto.user.UserUpdateRequest;
import com.soprag.model.entity.User;
import com.soprag.model.vo.UserVO;
import jakarta.servlet.http.HttpServletRequest;

public interface UserService extends IService<User> {

    long userRegister(String userAccount, String userPassword, String checkPassword, String jobRole);

    User userLogin(String userAccount, String userPassword, HttpServletRequest request);

    long addUser(UserAddRequest request);

    boolean updateUser(UserUpdateRequest request);

    User getLoginUser(HttpServletRequest request);

    boolean isAdmin(HttpServletRequest request);

    boolean userLogout(HttpServletRequest request);

    UserVO getUserVOById(long id);

    void cacheUser(User user);

    void evictUserCache(long id);
}
