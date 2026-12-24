package com.soprag.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.soprag.mapper.DocumentBlockMapper;
import com.soprag.model.entity.DocumentBlock;
import com.soprag.service.DocumentBlockService;
import org.springframework.stereotype.Service;

@Service
public class DocumentBlockServiceImpl extends ServiceImpl<DocumentBlockMapper, DocumentBlock> implements DocumentBlockService {
}
