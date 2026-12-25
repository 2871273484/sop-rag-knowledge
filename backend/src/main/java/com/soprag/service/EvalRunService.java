package com.soprag.service;

import com.soprag.model.vo.eval.EvalRunVO;

public interface EvalRunService {

    EvalRunVO startRun();

    EvalRunVO latest();
}
