package com.tlm.storecollab.manager.websocket.model.enums;

import cn.hutool.core.util.ObjUtil;
import com.tlm.storecollab.model.vo.UserVO;
import lombok.Getter;

@Getter
public enum PictureEditActionEnum {

    ZOOM_IN("放大", "zoom_in"),
    ZOOM_OUT("缩小", "zoom_out"),
    ROTATE_LEFT("向左旋转", "rotate_left"),
    ROTATE_RIGHT("向右旋转", "rotate_right");

    private final String text;
    private final String value;

    PictureEditActionEnum(String text, String value) {
        this.text = text;
        this.value = value;
    }

    public static PictureEditActionEnum getEnumByValue(String value) {
        if (ObjUtil.isEmpty(value)) return null;

        for (PictureEditActionEnum item : PictureEditActionEnum.values()) {
            if (item.getValue().equals(value)) {
                return item;
            }
        }
        return null;
    }

}

