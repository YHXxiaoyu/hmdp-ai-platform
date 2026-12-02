package com.hmdp.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.common.Result;
import com.hmdp.common.exception.BizException;
import com.hmdp.common.exception.ErrorCode;
import com.hmdp.domain.po.SeckillVoucher;
import com.hmdp.domain.po.Voucher;
import com.hmdp.mapper.VoucherMapper;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IVoucherService;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static com.hmdp.common.constant.RedisConstants.SECKILL_STOCK_KEY;

@Service
public class VoucherServiceImpl extends ServiceImpl<VoucherMapper, Voucher> implements IVoucherService {

    @Resource
    private ISeckillVoucherService seckillVoucherService;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Override
    public Result queryVoucherOfShop(Long shopId) {
        List<Voucher> vouchers = getBaseMapper().queryVoucherOfShop(shopId);
        return Result.ok(vouchers);
    }

    @Override
    public Result queryAllVoucherOfShop(Long shopId) {
        return Result.ok(getBaseMapper().queryAllVoucherOfShop(shopId));
    }

    @Override
    public long countActive(Long shopId) {
        return query()
                .eq("shop_id", shopId)
                .eq("status", 1)
                .count();
    }
    // ==================== 商家侧：券管理 ====================

    @Override
    public Result createVoucher(Voucher voucher) {
        validateVoucher(voucher, false);
        voucher.setType(0);
        voucher.setStatus(1);
        save(voucher);
        return Result.ok(voucher.getId());
    }

    @Override
    @Transactional
    public Result createSeckillVoucher(Voucher voucher) {
        validateVoucher(voucher, true);
        voucher.setType(1);
        voucher.setStatus(1);
        addSeckillVoucher(voucher);
        return Result.ok(voucher.getId());
    }

    @Override
    @Transactional
    public Result changeStatus(Long shopId, Long voucherId, Integer status) {
        if (status == null || (status != 1 && status != 2)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "status 只能是 1（上架）或 2（下架）");
        }
        Voucher voucher = getById(voucherId);
        if (voucher == null || !shopId.equals(voucher.getShopId())) {
            throw new BizException(ErrorCode.VOUCHER_NOT_FOUND);
        }
        update().set("status", status).eq("id", voucherId).update();

        // 秒杀券上下架时同步 Redis 库存：下架删掉，避免还能抢到
        if (Integer.valueOf(1).equals(voucher.getType())) {
            if (status == 2) {
                stringRedisTemplate.delete(SECKILL_STOCK_KEY + voucherId);
            } else {
                SeckillVoucher seckill = seckillVoucherService.getById(voucherId);
                if (seckill != null) {
                    stringRedisTemplate.opsForValue()
                            .set(SECKILL_STOCK_KEY + voucherId, seckill.getStock().toString());
                }
            }
        }
        return Result.ok();
    }

    @Override
    @Transactional
    public void addSeckillVoucher(Voucher voucher) {
        // 保存优惠券
        save(voucher);
        // 保存秒杀信息
        SeckillVoucher seckillVoucher = new SeckillVoucher();
        seckillVoucher.setVoucherId(voucher.getId());
        seckillVoucher.setStock(voucher.getStock());
        seckillVoucher.setBeginTime(voucher.getBeginTime());
        seckillVoucher.setEndTime(voucher.getEndTime());
        seckillVoucherService.save(seckillVoucher);

        // 库存预热到 Redis，秒杀时 Lua 直接扣
        stringRedisTemplate.opsForValue()
                .set(SECKILL_STOCK_KEY + seckillVoucher.getVoucherId(), voucher.getStock().toString());
    }

    /**
     * 创建券的统一校验。
     * 秒杀券多校验库存和时间窗，普通券只要金额合理。
     */
    private void validateVoucher(Voucher voucher, boolean seckill) {
        if (voucher == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "券信息不能为空");
        }
        if (StrUtil.isBlank(voucher.getTitle())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "券标题不能为空");
        }
        if (voucher.getPayValue() == null || voucher.getPayValue() <= 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "支付金额必须大于 0");
        }
        if (voucher.getActualValue() == null || voucher.getActualValue() <= voucher.getPayValue()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "抵扣金额必须大于支付金额");
        }
        if (seckill) {
            if (voucher.getStock() == null || voucher.getStock() <= 0) {
                throw new BizException(ErrorCode.BAD_REQUEST, "秒杀库存必须大于 0");
            }
            if (voucher.getBeginTime() == null || voucher.getEndTime() == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "秒杀券必须设置开始和结束时间");
            }
            if (!voucher.getEndTime().isAfter(voucher.getBeginTime())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "结束时间必须晚于开始时间");
            }
        }
    }
}