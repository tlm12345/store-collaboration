package com.tlm.storecollab.manager.websocket.model.dto;

import lombok.Data;

@Data
public class PictureEditRequestMessage {
    /**
     * 消息类型: enter_edit, exit_edit, edit_action
     */
    private String type;

    /**
     * 操作类型
     */
    private String editAction;
}
