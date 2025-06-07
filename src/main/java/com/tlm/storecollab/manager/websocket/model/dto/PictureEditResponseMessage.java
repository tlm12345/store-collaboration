package com.tlm.storecollab.manager.websocket.model.dto;

import com.tlm.storecollab.model.vo.UserVO;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class PictureEditResponseMessage {

    /**
     * 消息类型
     */
    private String type;

    /**
     * 消息内容
     */
    private String message;

    /**
     * 编辑操作
     */
    private String editAction;

    /**
     * 发起事件的用户信息
     */
    private UserVO user;
}
