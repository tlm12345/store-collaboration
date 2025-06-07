package com.tlm.storecollab.manager.websocket.model.enums;

import lombok.Getter;

@Getter
public enum PictureEditMessageEnum {

    INFO("发送消息", "info"),
    ERROR("发送错误", "error"),
    ENTER_EDIT("进入编辑", "enter_edit"),
//    EDIT_COMPLETED("完成编辑", "edit_completed"),
    EXIT_EDIT("退出编辑", "exit_edit"),
    EDIT_ACTION("编辑图片", "edit_action");


    private final String text;
    private final String value;

    PictureEditMessageEnum(String text, String value) {
        this.text = text;
        this.value = value;
    }

    public static PictureEditMessageEnum getEnumByValue(String value) {
        if (value == null || value.length() == 0) return null;

        for (PictureEditMessageEnum item : PictureEditMessageEnum.values()) {
            if (item.getValue().equals(value)) {
                return item;
            }
        }
        return null;
    }


}
