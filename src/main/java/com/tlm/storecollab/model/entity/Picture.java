package com.tlm.storecollab.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.io.Serializable;
import java.util.Date;
import lombok.Data;

/**
 * 图片
 * @TableName picture
 */
@TableName(value ="picture")
@Data
public class Picture implements Serializable {
    /**
     * id
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 图片 url
     */
    private String url;

    /**
     * 原始图片url
     */
    private String originalUrl;

    /**
     * 图像的原始名称
     */
    private String originalName;

    /**
     * 缩略图地址
     */
    private String thumbnailUrl;

    /**
     * 用来访问图像的key的前缀， 比如public/images.jpeg, accessKey=public/
     */
    private String accessKey;

    /**
     * 图片名称
     */
    private String name;

    /**
     * 简介
     */
    private String introduction;

    /**
     * 分类
     */
    private String category;

    /**
     * 标签（JSON 数组）
     */
    private String tags;

    /**
     * 图片体积
     */
    private Long picSize;

    /**
     * 图片宽度
     */
    private Integer picWidth;

    /**
     * 图片高度
     */
    private Integer picHeight;

    /**
     * 图片宽高比例
     */
    private Double picScale;

    /**
     * 图片格式
     */
    private String picFormat;

    /**
     * 图片主色调
     * 0xRRGGBB
     * example: 0x FFAA43 => 255 170 67
     */
    private String picAve;

    /**
     * 创建用户 id
     */
    private Long userId;

    /**
     * 空间 id(为空表示公共空间)
     */
    private Long spaceId;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 编辑时间
     */
    private Date editTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    /**
     * 是否删除
     */
    @TableLogic
    private Integer isDelete;

    /**
     * 当前审核状态
     */
    private Integer viewStatus;

    /**
     * 审核时间
     */
    private Date viewTime;

    /**
     * 审核人 id
     */
    private Long viewer;

    /**
     * 审核理由（原因）
     */
    private String viewMessage;
}