package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.common.Result;
import com.hmdp.domain.po.Voucher;

public interface IVoucherService extends IService<Voucher> {

    /** 用户端：查询店铺已上架的券 */
    Result queryVoucherOfShop(Long shopId);

    /** 商家端：查询店铺全部券（含已下架） */
    Result queryAllVoucherOfShop(Long shopId);

    /** 在售券数量（经营看板用） */
    long countActive(Long shopId);

    void addSeckillVoucher(Voucher voucher);

    Result createVoucher(Voucher voucher);

    Result createSeckillVoucher(Voucher voucher);

    Result changeStatus(Long shopId, Long voucherId, Integer status);
}