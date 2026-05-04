package com.tlm.storecollab.manager.upload;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.DateUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.RandomUtil;
import com.qcloud.cos.model.PutObjectResult;
import com.qcloud.cos.model.ciModel.persistence.CIObject;
import com.qcloud.cos.model.ciModel.persistence.ImageInfo;
import com.tlm.storecollab.common.ErrorCode;
import com.tlm.storecollab.config.CosClientConfig;
import com.tlm.storecollab.config.minio.MinioProperties;
import com.tlm.storecollab.exception.BusinessException;
import com.tlm.storecollab.manager.CosManager;
import com.tlm.storecollab.manager.image.WebPThumbnailUtil;
import com.tlm.storecollab.model.dto.file.UploadPictureResult;
import com.tlm.storecollab.utils.minio.MinioUtils;
import io.minio.ObjectWriteResponse;
import lombok.extern.slf4j.Slf4j;
import com.tlm.storecollab.manager.image.ImageHandler;

import javax.annotation.Resource;
import java.io.File;
import java.io.FileInputStream;
import java.util.Date;
import java.util.List;

import static com.tlm.storecollab.constant.PictureConstant.THUMBNAIL_FILENAME;

@Slf4j
public abstract class PictureUploadTemplate {

    @Resource
    private CosManager cosManager;

    @Resource
    private CosClientConfig cosClientConfig;

    @Resource
    private MinioUtils minioUtils;
    @Resource
    private MinioProperties minioProperties;

    /**
     * 上传图片
     * @param inputSource 输入源
     * @param uploadPathPrefix
     * @return
     */
    public UploadPictureResult uploadPicture(Object inputSource, String uploadPathPrefix){
        // 校验图片
        String ext = validPicture(inputSource);

        // 图片上传地址
        String uuid = RandomUtil.randomString(16);

        String originalFilename = getOriginalName(inputSource, ext);
        // 自己拼接文件上传路径，而不是使用原始文件名称，可以增强安全性
        String dateInfo = DateUtil.formatDate(new Date());
        String uploadFilename = String.format("%s_%s.%s", dateInfo, uuid, ext);
        String uploadPath = String.format("%s/%s", uploadPathPrefix, uploadFilename);
        File file = null;
        File thumbnailFile = null;
        try {
            // 创建临时文件
            file = File.createTempFile(uploadPath, null);
            // 下载文件
            downloadFile(inputSource, file);
            {
                // 上传原始文件
                minioUtils.uploadFile(minioProperties.getBucketName(), uploadPathPrefix, uploadFilename, file);
                // 上传缩略图
                String uploadThumbnailName = String.format(THUMBNAIL_FILENAME, (dateInfo + "_" + uuid), "webp");
                thumbnailFile = File.createTempFile(uploadThumbnailName, null);
                WebPThumbnailUtil.toWebPThumbnail(file, thumbnailFile, 100, 100, 80, WebPThumbnailUtil.FitMode.CONTAIN);
                minioUtils.uploadFile(minioProperties.getBucketName(), uploadPathPrefix, uploadThumbnailName, thumbnailFile);
            }
            // 获取图片信息对象
            ImageHandler.ImageInfo imageInfo = ImageHandler.extractImageInfo(file);
            UploadPictureResult uploadPictureResult = buildUploadPictureResult(imageInfo, uploadPathPrefix + uploadFilename, uploadFilename, file);
            uploadPictureResult.setOriginalName(originalFilename);

            return uploadPictureResult;
        } catch (Exception e) {
            log.error("图片上传到对象存储失败", e);
            log.error(e.getMessage());
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "上传失败");
        } finally {
            // 临时文件清理
            deleteTempFile(file);
            deleteTempFile(thumbnailFile);
        }
    }

    /**
     * 校验输入源
     * @param inputSource
     */
    public abstract String validPicture(Object inputSource);

    /**
     * 获取原始文件名
     * @param inputSource
     * @return
     */
    public abstract String getOriginalName(Object inputSource, String ext);

    /**
     * 下载文件
     * @param inputSource
     * @param file
     */
    public abstract void downloadFile(Object inputSource, File file);

    /**
     * 构建上传图片结果
     * @param imageInfo
     * @param compressedObj
     * @param uploadPath
     * @param originalFilename
     * @return
     */
    private UploadPictureResult buildUploadPictureResult(ImageInfo imageInfo, CIObject compressedObj, String uploadPath, String originalFilename) {
        UploadPictureResult uploadPictureResult = setUploadPictureResultCertainAttr(imageInfo, originalFilename, compressedObj, uploadPath);
        uploadPictureResult.setThumbnailUrl("");
        // 返回可访问的地址
        return uploadPictureResult;
    }

    private UploadPictureResult buildUploadPictureResult(ImageInfo imageInfo, String originalFilename, CIObject compressedObj, CIObject thumbnailObj, String uploadPath) {
        UploadPictureResult uploadPictureResult = setUploadPictureResultCertainAttr(imageInfo, originalFilename, compressedObj, uploadPath);
        uploadPictureResult.setThumbnailUrl(cosClientConfig.getHost() + "/" + thumbnailObj.getKey());
        // 返回可访问的地址
        return uploadPictureResult;
    }

    private UploadPictureResult buildUploadPictureResult(ImageInfo imageInfo, String uploadPath, File file) {
        UploadPictureResult uploadPictureResult = new UploadPictureResult();

        // 计算宽高
        int picWidth = imageInfo.getWidth();
        int picHeight = imageInfo.getHeight();
        double picScale = NumberUtil.round(picWidth * 1.0 / picHeight, 2).doubleValue();

        uploadPictureResult.setUrl("");
        uploadPictureResult.setThumbnailUrl("");
        uploadPictureResult.setOriginalUrl(cosClientConfig.getHost() + "/" + uploadPath);
        uploadPictureResult.setPicName(FileUtil.mainName(uploadPath));
        uploadPictureResult.setPicSize(FileUtil.size(file));
        uploadPictureResult.setPicWidth(imageInfo.getWidth());
        uploadPictureResult.setPicHeight(imageInfo.getHeight());
        uploadPictureResult.setPicScale(picScale);
        uploadPictureResult.setPicFormat(FileUtil.extName(uploadPath));
        uploadPictureResult.setPicAve(imageInfo.getAve());

        // 返回可访问的地址
        return uploadPictureResult;
    }

    private UploadPictureResult buildUploadPictureResult(ImageHandler.ImageInfo imageInfo, String accessKey, String filename, File file){
        UploadPictureResult uploadPictureResult = new UploadPictureResult();
        String url = generateAccessUrl(minioProperties.getEndpoint(), minioProperties.getBucketName(), accessKey);
        uploadPictureResult.setAccessKey(accessKey);
        String thumbnailUrl = generateAccessThumbnailUrl(minioProperties.getEndpoint(), minioProperties.getBucketName(), accessKey);
        uploadPictureResult.setUrl(url);
        uploadPictureResult.setThumbnailUrl(thumbnailUrl);
        uploadPictureResult.setOriginalUrl(url);
        uploadPictureResult.setPicName(FileUtil.getName(accessKey));
        uploadPictureResult.setPicSize(file.getTotalSpace());
        uploadPictureResult.setPicWidth(imageInfo.getWidth());
        uploadPictureResult.setPicHeight(imageInfo.getHeight());

        // 计算宽高
        int picWidth = imageInfo.getWidth();
        int picHeight = imageInfo.getHeight();
        double picScale = NumberUtil.round(picWidth * 1.0 / picHeight, 2).doubleValue();
        uploadPictureResult.setPicScale(picScale);
        uploadPictureResult.setPicFormat(imageInfo.getFormat());
        uploadPictureResult.setPicAve(imageInfo.getAve());
        return uploadPictureResult;
    }

    /**
     * 生成原始图像访问url
     * @param endpoint
     * @param bucketName
     * @param accessKey
     * @return
     */
    private String generateAccessUrl(String endpoint, String bucketName, String accessKey){
        StringBuilder sb = new StringBuilder();
        sb.append(endpoint).append("/").append(bucketName).append("/").append(accessKey);
        return sb.toString();
    }

    /**
     * 生成缩略图访问网址
     * @param endpoint
     * @param bucketName
     * @param accessKey
     * @return
     */
    private String generateAccessThumbnailUrl(String endpoint, String bucketName, String accessKey){
        StringBuilder sb = new StringBuilder();
        String[] split = accessKey.split("\\.");
        sb.append(endpoint).append("/").append(bucketName).append("/").append(String.format(THUMBNAIL_FILENAME, split[0], split[1]));
        return sb.toString();
    }



    private UploadPictureResult setUploadPictureResultCertainAttr(ImageInfo imageInfo, String originalFilename, CIObject compressedObj, String uploadPath) {
        // 计算宽高
        int picWidth = compressedObj.getWidth();
        int picHeight = compressedObj.getHeight();
        double picScale = NumberUtil.round(picWidth * 1.0 / picHeight, 2).doubleValue();
        // 封装返回结果
        UploadPictureResult uploadPictureResult = new UploadPictureResult();
        uploadPictureResult.setUrl(cosClientConfig.getHost() + "/" + compressedObj.getKey());
        uploadPictureResult.setOriginalUrl(cosClientConfig.getHost() + "/" + uploadPath);
        uploadPictureResult.setPicName(FileUtil.mainName(originalFilename));
        uploadPictureResult.setPicSize(Long.valueOf(compressedObj.getSize()));
        uploadPictureResult.setPicWidth(picWidth);
        uploadPictureResult.setPicHeight(picHeight);
        uploadPictureResult.setPicScale(picScale);
        uploadPictureResult.setPicFormat(FileUtil.extName(originalFilename));
        uploadPictureResult.setPicAve(imageInfo.getAve());
        return uploadPictureResult;
    }


    /**
     * 清理临时文件
     *
     * @param file
     */
    public void deleteTempFile(File file) {
        if (file == null) {
            return;
        }
        // 删除临时文件
        boolean deleteResult = file.delete();
        if (!deleteResult) {
            log.error("file delete error, filepath = {}", file.getAbsolutePath());
        }
    }
}
