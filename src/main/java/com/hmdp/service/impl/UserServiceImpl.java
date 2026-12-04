package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.common.Result;
import com.hmdp.common.context.UserHolder;
import com.hmdp.common.exception.BizException;
import com.hmdp.common.exception.ErrorCode;
import com.hmdp.domain.dto.LoginFormDTO;
import com.hmdp.domain.dto.PasswordUpdateDTO;
import com.hmdp.domain.dto.ProfileUpdateDTO;
import com.hmdp.domain.dto.RegisterFormDTO;
import com.hmdp.domain.dto.UserDTO;
import com.hmdp.domain.po.User;
import com.hmdp.domain.po.UserInfo;
import com.hmdp.mapper.UserMapper;
import com.hmdp.service.IUserInfoService;
import com.hmdp.service.IUserService;
import com.hmdp.utils.PasswordEncoder;
import com.hmdp.utils.RegexUtils;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpSession;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.data.redis.connection.BitFieldSubCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static com.hmdp.common.constant.RedisConstants.*;

/**
 * <p>
 * 服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
@Slf4j
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private IUserInfoService userInfoService;

    /**
     * 发送手机验证码
     */
    @Override
    public Result sendCode(String phone, HttpSession session) {
        if (RegexUtils.isPhoneInvalid(phone)) {
            return Result.fail("手机号格式无效");
        }
        String code = RandomUtil.randomNumbers(6);
        stringRedisTemplate.opsForValue()
                .set(LOGIN_CODE_KEY + phone, code, LOGIN_CODE_TTL, TimeUnit.MINUTES);

        log.debug("发送验证码成功，验证码：{}", code);
        return Result.ok();
    }

    /**
     * 登录功能：手机号 + 验证码，或手机号 + 密码。
     *
     * 两条路最后都调用 issueToken()，签出来的 token 完全一样，
     * 后续接口不需要区分用户是用哪种方式登录的。
     */
    @Override
    public Result login(LoginFormDTO loginForm, HttpSession session) {
        // 1. 验证手机号
        if (RegexUtils.isPhoneInvalid(loginForm.getPhone())) {
            return Result.fail("手机号格式无效");
        }

        User user = query().eq("phone", loginForm.getPhone()).one();

        if (StrUtil.isNotBlank(loginForm.getPassword())) {
            // 2a. 密码登录。
            // 用户不存在、没设置过密码、密码错误，统一返回同一句话，
            // 避免别人用「用户不存在 vs 密码错误」来枚举手机号
            if (user == null
                    || StrUtil.isBlank(user.getPassword())
                    || !PasswordEncoder.matches(user.getPassword(), loginForm.getPassword())) {
                return Result.fail("手机号或密码错误");
            }
        } else {
            // 2b. 验证码登录
            String cacheCode = stringRedisTemplate.opsForValue()
                    .get(LOGIN_CODE_KEY + loginForm.getPhone());
            if (cacheCode == null || !cacheCode.equals(loginForm.getCode())) {
                return Result.fail("验证码错误");
            }
            // 验证码一次性使用：登录成功立刻删掉，防止同一条码被反复用
            stringRedisTemplate.delete(LOGIN_CODE_KEY + loginForm.getPhone());

            // 不存在则创建用户（登录即注册）
            if (user == null) {
                user = createUserWithPhone(loginForm.getPhone());
            }
        }

        // 3. 签发 token
        return issueToken(user);
    }

    /**
     * 注册：手机号 + 验证码 + 密码。
     *
     * 和验证码登录的区别：
     * - 必须设置密码
     * - 已有密码的账号直接拒绝，让用户去登录
     * - 老用户（验证码登录时自动创建、密码为空）允许补设密码
     */
    @Override
    public Result register(RegisterFormDTO dto) {
        // 1. 验证码和登录共用同一个 key
        String cacheCode = stringRedisTemplate.opsForValue()
                .get(LOGIN_CODE_KEY + dto.getPhone());
        if (cacheCode == null || !cacheCode.equals(dto.getCode())) {
            return Result.fail("验证码错误");
        }
        // 一次性使用
        stringRedisTemplate.delete(LOGIN_CODE_KEY + dto.getPhone());

        User user = query().eq("phone", dto.getPhone()).one();

        // 2. 已经设置过密码的账号不允许重复注册
        if (user != null && StrUtil.isNotBlank(user.getPassword())) {
            return Result.fail(ErrorCode.USER_ALREADY_EXISTS.getCode(),
                    "手机号已注册，请直接登录");
        }

        if (user == null) {
            // 3a. 全新用户：建号 + 密码入库
            user = new User();
            user.setPhone(dto.getPhone());
            user.setNickName("用户" + dto.getPhone());
            user.setPassword(PasswordEncoder.encode(dto.getPassword()));
            save(user);
        } else {
            // 3b. 老用户（登录即注册留下的空密码）：验证码已证明手机号归属，
            //     允许直接补设密码
            update().set("password", PasswordEncoder.encode(dto.getPassword()))
                    .eq("id", user.getId())
                    .update();
        }

        // 4. 注册成功直接登录
        return issueToken(getById(user.getId()));
    }

    /**
     * 登出：删除 Redis 里的登录令牌，后续请求再带这个 token 就查不到用户了。
     */
    @Override
    public Result logout(String token) {
        if (StrUtil.isNotBlank(token)) {
            stringRedisTemplate.delete(LOGIN_USER_KEY + token);
        }
        return Result.ok();
    }

    @Override
    public Result updatePassword(PasswordUpdateDTO dto) {
        UserDTO current = UserHolder.getUser();
        if (current == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }

        User user = getById(current.getId());
        if (user == null) {
            throw new BizException(ErrorCode.USER_NOT_FOUND);
        }

        // 已经设置过密码的，必须先验证原密码；
        // 第一次设置（password 为空）直接放行
        if (StrUtil.isNotBlank(user.getPassword())) {
            if (StrUtil.isBlank(dto.getOldPassword())
                    || !PasswordEncoder.matches(user.getPassword(), dto.getOldPassword())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "原密码不正确");
            }
        }

        update().set("password", PasswordEncoder.encode(dto.getNewPassword()))
                .eq("id", user.getId())
                .update();
        return Result.ok();
    }

    /**
     * 修改个人资料。
     *
     * 昵称 / 头像在 tb_user；城市 / 简介 / 性别 / 生日在 tb_user_info。
     * tb_user_info 可能还没有这一行（注册时没建），这里顺手补一条。
     */
    @Override
    public Result updateProfile(ProfileUpdateDTO dto) {
        Long userId = UserHolder.getUser().getId();
        User user = getById(userId);
        if (user == null) {
            return Result.fail("用户不存在");
        }

        if (StrUtil.isNotBlank(dto.getNickName())) {
            user.setNickName(dto.getNickName().trim());
        }
        if (StrUtil.isNotBlank(dto.getIcon())) {
            user.setIcon(dto.getIcon());
        }
        user.setUpdateTime(LocalDateTime.now());
        updateById(user);

        UserInfo info = userInfoService.getById(userId);
        if (info == null) {
            info = new UserInfo()
                    .setUserId(userId)
                    .setFans(0)
                    .setFollowee(0)
                    .setCredits(0);
        }
        if (StrUtil.isNotBlank(dto.getCity())) {
            info.setCity(dto.getCity().trim());
        }
        if (dto.getIntroduce() != null) {
            info.setIntroduce(dto.getIntroduce());
        }
        if (dto.getGender() != null) {
            info.setGender(dto.getGender());
        }
        if (dto.getBirthday() != null) {
            info.setBirthday(dto.getBirthday());
        }
        info.setUpdateTime(LocalDateTime.now());
        userInfoService.saveOrUpdate(info);

        return Result.ok(BeanUtil.copyProperties(user, UserDTO.class));
    }

    /**
     * 签到功能
     */
    @Override
    public Result sign() {
        Long userId = UserHolder.getUser().getId();
        LocalDateTime now = LocalDateTime.now();
        String keySuffix = now.format(DateTimeFormatter.ofPattern("yyyyMM"));
        String key = USER_SIGN_KEY + userId + keySuffix;
        int dayOfMonth = now.getDayOfMonth();
        stringRedisTemplate.opsForValue().setBit(key, dayOfMonth - 1, true);
        return Result.ok();
    }

    /**
     * 签到天数
     */
    @Override
    public Result signCount() {
        Long userId = UserHolder.getUser().getId();
        LocalDateTime now = LocalDateTime.now();
        String keySuffix = now.format(DateTimeFormatter.ofPattern("yyyyMM"));
        String key = USER_SIGN_KEY + userId + keySuffix;
        int dayOfMonth = now.getDayOfMonth();
        // 获取签到记录
        List<Long> result = stringRedisTemplate.opsForValue().bitField(
                key,
                BitFieldSubCommands
                        .create()
                        .get(BitFieldSubCommands.BitFieldType.unsigned(dayOfMonth)).valueAt(0)
        );
        // 判断是否签到
        if (result == null || result.size() == 0) {
            return Result.ok(0);
        }
        Long num = result.get(0);
        int count = 0;
        if (num == 0 || num == null) {
            return Result.ok(0);
        }
        // 计算连续签到天数，从右向左数，第一个0的位置，即为连续签到天数
        while (true) {
            if ((num & 1) == 0) {
                break;
            } else {
                count++;
            }
            num >>>= 1;
        }
        return Result.ok(count);
    }

    /** 登录和注册共用：把用户信息写进 Redis，返回 token */
    private Result issueToken(User user) {
        String token = UUID.randomUUID().toString();
        UserDTO userDTO = new UserDTO();
        BeanUtils.copyProperties(user, userDTO);
        Map<String, Object> userMap = BeanUtil.beanToMap(userDTO, new HashMap<>(),
                CopyOptions.create().setIgnoreNullValue(true)
                        .setFieldValueEditor((fieldName, fieldValue) -> fieldValue.toString()));

        stringRedisTemplate.opsForHash().putAll(LOGIN_USER_KEY + token, userMap);
        stringRedisTemplate.expire(LOGIN_USER_KEY + token, LOGIN_USER_TTL, TimeUnit.MINUTES);
        return Result.ok(token);
    }

    private User createUserWithPhone(String phone) {
        User user = new User();
        user.setPhone(phone);
        user.setNickName("用户" + phone);
        save(user);
        return user;
    }
}