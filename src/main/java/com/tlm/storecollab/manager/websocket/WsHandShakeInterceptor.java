package com.tlm.storecollab.manager.websocket;

import cn.hutool.core.util.ObjectUtil;
import com.tlm.storecollab.common.ErrorCode;
import com.tlm.storecollab.common.ThrowUtils;
import com.tlm.storecollab.constant.SpaceUserPermissionConstant;
import com.tlm.storecollab.exception.BusinessException;
import com.tlm.storecollab.manager.auth.SpaceUserAuthManager;
import com.tlm.storecollab.manager.auth.model.SpaceUserPermission;
import com.tlm.storecollab.model.entity.Picture;
import com.tlm.storecollab.model.entity.Space;
import com.tlm.storecollab.model.entity.User;
import com.tlm.storecollab.service.PictureService;
import com.tlm.storecollab.service.SpaceService;
import com.tlm.storecollab.service.SpaceUserService;
import com.tlm.storecollab.service.UserService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;

/**
 * wesocket连接请求拦截器
 */
@Slf4j
@Component
public class WsHandShakeInterceptor implements HandshakeInterceptor {

    @Resource
    private UserService userService;

    @Resource
    private PictureService pictureService;

    @Resource
    private SpaceService spaceService;

    @Resource
    private SpaceUserAuthManager spaceUserAuthManager;

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler, Map<String, Object> attributes) throws Exception {
        // 进行登录校验和权限校验
        if (request instanceof ServletServerHttpRequest){
            // 首先从ServerHttpRequest中获取ServletServerHttpRequest
            HttpServletRequest servletRequest = ((ServletServerHttpRequest) request).getServletRequest();
            // 获取用户登录态
            User loginUser = userService.getLoginUser(servletRequest);
            if (loginUser == null){
                log.error("用户未登录");
                return false;
            }

            // 从请求中获取要编辑的图片id
            String pictureId = servletRequest.getParameter("pictureId");
            if (ObjectUtil.isEmpty(pictureId)){
                log.error("图片id不能为空");
                return false;
            }

            // 校验图片是否存在
            Picture picture = pictureService.getById(pictureId);
            if (ObjectUtil.isEmpty(picture)){
                log.error("图片不存在, 拒绝握手");
                return false;
            }

            Long spaceId = picture.getSpaceId();
            Space space = spaceService.getById(spaceId);
            if (ObjectUtil.isEmpty(space)){
                log.error("用户:: {} , 请求空间::{}不存在, 拒绝握手", loginUser.getId(), spaceId);
                return false;
            }

            // 校验用户是否具有编辑该图片的权限
            List<String> permissionList = spaceUserAuthManager.getPermissionList(space, loginUser);
            if (!permissionList.contains(SpaceUserPermissionConstant.PICTURE_EDIT)){
                log.error("用户 :: {} 没有编辑图片 :: {} 的权限", loginUser.getId(), pictureId);
                return false;
            }

            // 设置属性值
            attributes.put("pictureId", pictureId);
            attributes.put("spaceId", spaceId);
            attributes.put("user", loginUser);
            attributes.put("userId", loginUser.getId());

            return true;
        }
        return false;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler, Exception exception) {

    }
}
