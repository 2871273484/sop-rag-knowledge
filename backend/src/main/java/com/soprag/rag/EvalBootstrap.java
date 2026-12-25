package com.soprag.rag;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.soprag.mapper.EvalRunMapper;
import com.soprag.model.entity.EvalRun;
import com.soprag.service.EvalCaseService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.Date;
import java.util.List;

@Slf4j
@Component
public class EvalBootstrap implements ApplicationRunner {

    @Resource
    private EvalCaseService evalCaseService;

    @Resource
    private EvalRunMapper evalRunMapper;

    @Override
    public void run(ApplicationArguments args) {
        try {
            evalCaseService.ensureReady();
            List<EvalRun> stale = evalRunMapper.selectList(new LambdaQueryWrapper<EvalRun>()
                    .eq(EvalRun::getStatus, "running"));
            for (EvalRun run : stale) {
                run.setStatus("failed");
                run.setMessage("服务重启，上一轮评测中断");
                run.setFinishTime(new Date());
                evalRunMapper.updateById(run);
            }
            log.info("Eval set ready, count={}", evalCaseService.listActive().size());
        } catch (Exception e) {
            log.warn("评测集初始化跳过: {}", e.getMessage());
        }
    }
}
