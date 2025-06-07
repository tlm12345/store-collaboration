package com.tlm.storecollab.manager.websocket;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.json.JSONUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.tlm.storecollab.manager.websocket.model.dto.PictureEditRequestMessage;
import com.tlm.storecollab.manager.websocket.model.dto.PictureEditResponseMessage;
import com.tlm.storecollab.manager.websocket.model.enums.PictureEditActionEnum;
import com.tlm.storecollab.manager.websocket.model.enums.PictureEditMessageEnum;
import com.tlm.storecollab.model.dto.picture.PictureEditRequest;
import com.tlm.storecollab.model.entity.User;
import com.tlm.storecollab.model.vo.UserVO;
import com.tlm.storecollab.service.UserService;
import lombok.extern.slf4j.Slf4j;
import org.codehaus.groovy.runtime.metaclass.ConcurrentReaderHashMap;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import javax.annotation.Resource;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static com.tlm.storecollab.manager.websocket.model.enums.PictureEditMessageEnum.ENTER_EDIT;
import static com.tlm.storecollab.manager.websocket.model.enums.PictureEditMessageEnum.EXIT_EDIT;

@Component
@Slf4j
public class PictureEditHandler extends TextWebSocketHandler {
    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        Map<String, Object> attributes = session.getAttributes();
        Long userId = (Long) attributes.get("userId");
        User user = (User) attributes.get("user");
        Long pictureId = (Long) attributes.get("pictureId");

        Set<WebSocketSession> webSocketSessions = pictureSessionMap.get(pictureId);
        if (webSocketSessions.contains(session)){
            webSocketSessions.remove(session);
            if (webSocketSessions.isEmpty()){
                pictureSessionMap.remove(pictureId);
            }
        }

        PictureEditResponseMessage response = new PictureEditResponseMessage();
        response.setType(PictureEditMessageEnum.INFO.getValue());
        response.setMessage(String.format("%s 用户退出协同编辑", user.getUserName()));
        broadCastToOtherSession(pictureId, response);
    }

    @Resource
    private UserService userService;
    /**
     * 正在编辑某张图片的用户
     * key : pictureId, value : userId
     */
    private final Map<Long, Long> pictureEditingUserMap = new ConcurrentHashMap<>();

    /**
     * 同时在协作编辑某张图片的用户会话集合
     * key : pictureId, value : websocketSession set
     */
    private final Map<Long, Set<WebSocketSession>> pictureSessionMap = new ConcurrentReaderHashMap();

    /**
     * 在协同编辑过程中，正在编辑的用户对图片进行的操作
     */
    private final Map<Long, LinkedList<PictureEditActionEnum>> actionHasAppliedOnPictureMap = new ConcurrentReaderHashMap();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {

        // 获取属性
        Map<String, Object> attributes = session.getAttributes();
        Long userId = (Long) attributes.get("userId");
        Long pictureId = (Long) attributes.get("pictureId");

        // 通知同一张图片下所有其他协作者
        Set<WebSocketSession> websocketSet = pictureSessionMap.getOrDefault(pictureId, new HashSet<>());
        PictureEditResponseMessage message = new PictureEditResponseMessage();
        message.setType(PictureEditMessageEnum.INFO.getValue());
        message.setMessage("用户" + userId + "进入编辑");
        broadCastToOtherSession(pictureId, message, session);
        // 获取已有的操作列表
        LinkedList<PictureEditActionEnum> actionList = actionHasAppliedOnPictureMap.getOrDefault(pictureId, new LinkedList<>());
        session.sendMessage(new TextMessage(JSONUtil.toJsonStr(actionList)));

        // 将当前连接的用户会话存入map中
        websocketSet.add(session);
        pictureSessionMap.put(pictureId, websocketSet);
    }
    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        // 获取请求负载， 转化为相应的bean
        String payload = message.getPayload();
        PictureEditRequestMessage pictureEditRequestMessage = JSONUtil.toBean(payload, PictureEditRequestMessage.class);

        // 获取当前用户的操作类型
        User user = (User) session.getAttributes().get("user");
        Long pictureId = (Long) session.getAttributes().get("pictureId");
        String type = pictureEditRequestMessage.getType();
        PictureEditMessageEnum editMessageEnum = PictureEditMessageEnum.getEnumByValue(type);
        switch (editMessageEnum){
            case ENTER_EDIT:
                handleEnterEditMessage(pictureEditRequestMessage, session, user, pictureId);
                break;
            case EXIT_EDIT:
                handleExitEditMessage(pictureEditRequestMessage, session, user, pictureId);
                break;
            case EDIT_ACTION:
                handleEditActionMessage(pictureEditRequestMessage, session, user, pictureId);
                break;
            // 当用户退出编辑时，即完成编辑，同时删除操作缓存
//            case EDIT_COMPLETED:
//                handleEditCompletedMessage(pictureEditRequestMessage, session, user, pictureId);
//                break;
            default:
                PictureEditResponseMessage response = new PictureEditResponseMessage();
                response.setType(PictureEditMessageEnum.ERROR.getValue());
                response.setMessage("消息类型错误");
                response.setUser(userService.getUserVO(user));
                session.sendMessage(new TextMessage(JSONUtil.toJsonStr(response)));
                break;
        }


    }

    private void broadCastToOtherSession(Long pictureId, PictureEditResponseMessage message, WebSocketSession exclude) throws IOException {
        Set<WebSocketSession> webSocketSessions = pictureSessionMap.get(pictureId);
        for (WebSocketSession webSocketSession : webSocketSessions) {
            if (webSocketSession != null && webSocketSession.equals(exclude)){
                continue;
            }

            // 创建 ObjectMapper
            ObjectMapper objectMapper = new ObjectMapper();
            // 配置序列化：将 Long 类型转为 String，解决丢失精度问题
            SimpleModule module = new SimpleModule();
            module.addSerializer(Long.class, ToStringSerializer.instance);
            module.addSerializer(Long.TYPE, ToStringSerializer.instance); // 支持 long 基本类型
            objectMapper.registerModule(module);
            // 序列化为 JSON 字符串
            String messageStr = objectMapper.writeValueAsString(message);
            TextMessage textMessage = new TextMessage(messageStr);
            if (webSocketSession.isOpen()){
                webSocketSession.sendMessage(textMessage);
            }
        }
    }
    private void broadCastToOtherSession(Long pictureId, PictureEditResponseMessage message) throws IOException {
        broadCastToOtherSession(pictureId, message, null);
    }




    /**
     * 处理图片编辑请求
     * @param pictureEditRequestMessage
     * @param session
     * @param user
     * @param pictureId
     */
    private void handleEditActionMessage(PictureEditRequestMessage pictureEditRequestMessage, WebSocketSession session, User user, Long pictureId) {
        // 判断当前用户是否是正在编辑图片的用户
        Long aLong = pictureEditingUserMap.get(pictureId);
        if (ObjectUtil.isNotEmpty(aLong) && aLong.equals(user.getId())) {
            String editAction = pictureEditRequestMessage.getEditAction();
            PictureEditActionEnum editActionEnum = PictureEditActionEnum.getEnumByValue(editAction);

            PictureEditResponseMessage response = new PictureEditResponseMessage();
            response.setEditAction(editActionEnum.getValue());
            response.setType(PictureEditMessageEnum.EDIT_ACTION.getValue());
            response.setUser(UserVO.objToVO(user));

            // 将当前用户的操作记录到该图片的操作记录中
            LinkedList<PictureEditActionEnum> actionList = actionHasAppliedOnPictureMap.getOrDefault(pictureId, new LinkedList<>());
            actionList.add(editActionEnum);

            try {
                broadCastToOtherSession(pictureId, response, session);
            } catch (IOException e) {
                log.error("broadCastToOtherSession error, pictureId = {}, userId = {}", pictureId, user.getId(),e);
            }
        }
    }

    /**
     * 处理退出编辑的消息
     * @param pictureEditRequestMessage
     * @param session
     * @param user
     * @param pictureId
     */
    private void handleExitEditMessage(PictureEditRequestMessage pictureEditRequestMessage, WebSocketSession session, User user, Long pictureId) {
        // 判断当前要退出的用户是否是正在编辑的用户
        if (pictureEditingUserMap.containsKey(pictureId)){
            Long aLong = pictureEditingUserMap.get(pictureId);
            if (aLong.equals(user.getId())){
                pictureEditingUserMap.remove(pictureId);
                // 清理用户的操作缓存
                actionHasAppliedOnPictureMap.remove(pictureId);
                try {
                    PictureEditResponseMessage response = new PictureEditResponseMessage();
                    response.setType(PictureEditMessageEnum.EXIT_EDIT.getValue());
                    response.setMessage(String.format("用户 %s 已经退出编辑", user.getId()));
                    broadCastToOtherSession(pictureId, response, session);
                }catch (Exception e){
                    log.error("broadcast error, 用户 {} 退出编辑广播失败", user.getId(),e);
                }
            }
        }


    }

    /**
     * 处理用户要编辑图片的请求
     * @param pictureEditRequestMessage
     * @param session
     * @param user
     * @param pictureId
     */
    private void handleEnterEditMessage(PictureEditRequestMessage pictureEditRequestMessage, WebSocketSession session, User user, Long pictureId) {
        // 判断当前图片是否有人正在编辑
        if (!pictureEditingUserMap.containsKey(pictureId)){
            // 当前无人在编辑
            // 将当前用户设置为正在编辑指定图片的用户
            pictureEditingUserMap.put(pictureId, user.getId());
            Set<WebSocketSession> webSocketSet = pictureSessionMap.getOrDefault(pictureId, new HashSet<>());
            webSocketSet.add(session);
            // 将当前用户加入到指定图片的会话集合中
            pictureSessionMap.put(pictureId, webSocketSet);

            try {
                PictureEditResponseMessage responseMessage = new PictureEditResponseMessage();
                responseMessage.setType(PictureEditMessageEnum.ENTER_EDIT.getValue());
                responseMessage.setUser(UserVO.objToVO(user));
                responseMessage.setMessage(String.format("%s 用户开始编辑图片", user.getId()));
                broadCastToOtherSession(pictureId, responseMessage);
            } catch (IOException e) {
                log.error("广播 用户{} 进入编辑失败", user.getId(), e);
            }

        }
    }
}
