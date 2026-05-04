package com.tlm.storecollab.model.dto.file;

import com.tlm.storecollab.model.entity.Picture;
import lombok.Data;

/**
 * 上传图片的结果
 */
@Data
public class UploadPictureResult {

    /**
     * 图片地址
     */
    private String url;

    /**
     * 缩略图 url
     */
    private String thumbnailUrl;

    /**
     * 访问图像的key
     */
    private String accessKey;

    /**
     * 图片原始名称
     */
    private String originalName;

    /**
     * 图片原始地址
     */
    private String originalUrl;

    /**
     * 图片名称
     */
    private String picName;

    /**
     * 文件体积
     */
    private Long picSize;

    /**
     * 图片宽度
     */
    private int picWidth;

    /**
     * 图片高度
     */
    private int picHeight;

    /**
     * 图片宽高比
     */
    private Double picScale;

    /**
     * 图片格式
     */
    private String picFormat;

    /**
     * 图片主色调
     */
    private String picAve;

    public void uploadPictureResultToPicture(Picture p){
        p.setUrl(this.getUrl());
        p.setOriginalUrl(this.getOriginalUrl());
        p.setName(this.getPicName());
        p.setPicSize(this.getPicSize());
        p.setPicWidth(this.getPicWidth());
        p.setPicHeight(this.getPicHeight());
        p.setPicScale(this.getPicScale());
        p.setPicFormat(this.getPicFormat());
        p.setPicAve(this.getPicAve());
        p.setOriginalName(this.getPicName());
        p.setAccessKey(this.getAccessKey());
        p.setThumbnailUrl(this.getThumbnailUrl());
    }
}