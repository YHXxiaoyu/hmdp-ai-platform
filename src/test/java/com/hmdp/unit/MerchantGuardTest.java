package com.hmdp.unit;

import com.hmdp.common.context.UserHolder;
import com.hmdp.common.exception.BizException;
import com.hmdp.domain.dto.UserDTO;
import com.hmdp.domain.po.Shop;
import com.hmdp.mapper.ShopMapper;
import com.hmdp.utils.MerchantGuard;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * 商家身份校验：所有 /merchant/** 接口的第一道门。
 */
@ExtendWith(MockitoExtension.class)
class MerchantGuardTest {

    @Mock
    private ShopMapper shopMapper;

    @InjectMocks
    private MerchantGuard merchantGuard;

    @BeforeEach
    void login() {
        UserDTO user = new UserDTO();
        user.setId(7L);
        UserHolder.saveUser(user);
    }

    @AfterEach
    void logout() {
        UserHolder.removeUser();
    }

    @Test
    @DisplayName("未登录直接 401")
    void rejectsAnonymous() {
        UserHolder.removeUser();
        assertThatThrownBy(() -> merchantGuard.currentUserId())
                .isInstanceOf(BizException.class)
                .hasMessageContaining("登录");
    }

    @Test
    @DisplayName("shopId 为空报 400")
    void rejectsNullShopId() {
        assertThatThrownBy(() -> merchantGuard.requireOwnShop(null))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(400);
    }

    @Test
    @DisplayName("店铺不存在报 2001")
    void rejectsMissingShop() {
        when(shopMapper.selectById(1L)).thenReturn(null);
        assertThatThrownBy(() -> merchantGuard.requireOwnShop(1L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(2001);
    }

    @Test
    @DisplayName("不是店主报 403")
    void rejectsOtherOwnersShop() {
        when(shopMapper.selectById(1L)).thenReturn(new Shop().setId(1L).setOwnerId(99L));
        assertThatThrownBy(() -> merchantGuard.requireOwnShop(1L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(403);
    }

    @Test
    @DisplayName("店主本人通过并返回店铺")
    void allowsOwner() {
        Shop shop = new Shop().setId(1L).setOwnerId(7L).setName("拾味小馆");
        when(shopMapper.selectById(1L)).thenReturn(shop);
        assertThat(merchantGuard.requireOwnShop(1L)).isSameAs(shop);
    }
}
