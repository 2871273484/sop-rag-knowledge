package com.soprag.model.dto.retrieve;

import lombok.Data;

import java.io.Serializable;

@Data
public class RetrieveRequest implements Serializable {

    private String query;

    private static final long serialVersionUID = 1L;
}
