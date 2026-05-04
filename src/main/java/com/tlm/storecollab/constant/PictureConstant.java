package com.tlm.storecollab.constant;

public interface PictureConstant {

    // region 图片审核状态
    String REVIEWING = "reviewing";
    String PASS = "pass";
    String REJECTED = "rejected";
    // endregion

    // region 审核信息
    String ADMIN_CREATE = "Admin create this picture.";

    // endregion

    // region 用户存储图像的key构造模板
    String PUBLIC_KEY = "public/%s";  // public/{fileName}
    String PRIVATE_KEY = "private/%s/%s";  // private/{userId}/{fileName}
    String THUMBNAIL_FILENAME = "%s_thumbnail.%s";
    // endregion

}
