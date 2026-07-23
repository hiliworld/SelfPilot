package com.selfpilot.server.module.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.selfpilot.server.common.exception.BusinessException;
import com.selfpilot.server.common.security.JwtTokenProvider;
import com.selfpilot.server.common.util.DateTimeUtils;
import com.selfpilot.server.module.user.dto.LoginRequest;
import com.selfpilot.server.module.user.dto.LoginResponse;
import com.selfpilot.server.module.user.dto.RegisterRequest;
import com.selfpilot.server.module.user.dto.UserResponse;
import com.selfpilot.server.module.user.entity.UserEntity;
import com.selfpilot.server.module.user.mapper.UserMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class UserService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;

    public UserService(UserMapper userMapper, PasswordEncoder passwordEncoder, JwtTokenProvider jwtTokenProvider) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @Transactional
    public UserResponse register(RegisterRequest request) {
        String username = request.username().trim();
        Long count = userMapper.selectCount(new LambdaQueryWrapper<UserEntity>()
                .eq(UserEntity::getUsername, username));
        if (count > 0) {
            throw new BusinessException("用户名已存在");
        }

        UserEntity user = new UserEntity();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setDisplayName(resolveDisplayName(request.displayName(), username));
        user.setCreatedAt(DateTimeUtils.now());
        user.setUpdatedAt(DateTimeUtils.now());
        userMapper.insert(user);
        return UserResponse.from(user);
    }

    public LoginResponse login(LoginRequest request) {
        UserEntity user = userMapper.selectOne(new LambdaQueryWrapper<UserEntity>()
                .eq(UserEntity::getUsername, request.username().trim()));
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BusinessException("用户名或密码错误");
        }
        return new LoginResponse(jwtTokenProvider.createToken(user), UserResponse.from(user));
    }

    public UserResponse current(Long userId) {
        UserEntity user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(401, "用户不存在或登录已失效");
        }
        return UserResponse.from(user);
    }

    private String resolveDisplayName(String displayName, String username) {
        if (StringUtils.hasText(displayName)) {
            return displayName.trim();
        }
        return username;
    }
}
