package com.soprag.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@TableName(value = "\"user\"")
@Data
public class User implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("\"userName\"")
    private String userName;

    @TableField("\"userAccount\"")
    private String userAccount;

    @TableField("\"userAvatar\"")
    private String userAvatar;

    private Integer gender;

    @TableField("\"userRole\"")
    private String userRole;

    @TableField("\"jobRole\"")
    private String jobRole;

    @TableField("\"userPassword\"")
    private String userPassword;

    @TableField("\"createTime\"")
    private Date createTime;

    @TableField("\"updateTime\"")
    private Date updateTime;

    @TableLogic
    @TableField("\"isDelete\"")
    private Integer isDelete;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}
