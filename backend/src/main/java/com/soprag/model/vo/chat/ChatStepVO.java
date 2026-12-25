package com.soprag.model.vo.chat;

import lombok.Data;

import java.io.Serializable;

@Data
public class ChatStepVO implements Serializable {

    private String type;

    private String title;

    private String detail;

    private static final long serialVersionUID = 1L;
}
