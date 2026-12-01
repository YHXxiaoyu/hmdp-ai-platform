"""生成演示种子数据：探店笔记 + 评论 + 优惠券。

为什么要有这个脚本：
原版 hmdp 的种子数据只有 4 篇笔记、0 条评论、1 张券，
在这个量级上做 RAG 检索评测等于「库里有什么都能搜到」，
根本看不出 embedding 和切分的好坏。

数据规律：
- 固定随机种子，重复执行结果一致（可复现）
- 用 REPLACE INTO + 固定 id 段，重复导入不会产生重复行
- 内容按店铺菜系生成，不是随机汉字，检索才有真实语义

用法：
    python generate_seed.py            # 生成 02_demo_data.sql
"""

import random
from datetime import datetime, timedelta
from pathlib import Path

SEED = 20261201
OUT = Path(__file__).parent / "02_demo_data.sql"

# id 段：避开原有数据（blog 最大 7，voucher 最大 1）
BLOG_ID_START = 1000
COMMENT_ID_START = 1000
VOUCHER_ID_START = 100

BLOG_COUNT = 150      # 笔记总数
COMMENT_PER_BLOG = (2, 5)   # 每篇笔记的评论条数区间

# ┈┈┈┈┈┈ 14 家店：id → (菜系配置键, 店名, 真实商圈, 真实人均) ┈┈┈┈┈┈
# 商圈和人均必须是店铺的真实值：随机拼会让知识库出现
# 「海底捞人均290」这种假信息，检索结果直接失真。
SHOPS = {
    1: ("chachanteng", "103茶餐厅", "大关", 80),
    2: ("tongguo", "蔡馬洪涛烤肉·老北京铜锅涮羊肉", "拱宸桥/上塘", 85),
    3: ("hangbang", "新白鹿餐厅(运河上街店)", "运河上街", 61),
    4: ("western", "Mamala(杭州远洋乐堤港店)", "拱宸桥/上塘", 290),
    5: ("haidilao", "海底捞火锅(水晶城购物中心店）", "大关", 104),
    6: ("tongguo", "幸福里老北京涮锅（丝联店）", "拱宸桥/上塘", 130),
    7: ("kaoyu", "炉鱼(拱墅万达广场店)", "北部新城", 85),
    8: ("rliao", "浅草屋寿司（运河上街店）", "运河上街", 88),
    9: ("yangxiezi", "羊老三羊蝎子牛仔排北派炭火锅(运河上街店)", "运河上街", 101),
    10: ("ktv", "开乐迪KTV（运河上街店）", "运河上街", 67),
    11: ("ktv", "INLOVE KTV(水晶城店)", "水晶城", 75),
    12: ("ktv", "魅(杭州远洋乐堤港店)", "远洋乐堤港", 88),
    13: ("ktv", "讴K拉量贩KTV(北城天地店)", "D32天阳购物中心", 58),
    14: ("ktv", "星聚会KTV(拱墅区万达店)", "北部新城", 60),
}

# 餐饮店多写笔记，KTV 少一些
BLOG_WEIGHTS = {i: (3 if SHOPS[i][0] == "ktv" else 16) for i in SHOPS}

CUISINE = {
    "chachanteng": {
        "label": "港式茶餐厅",
        "dishes": ["黯然销魂饭", "菠萝油", "干炒牛河", "丝袜奶茶", "漏奶华", "烧鹅双拼", "鲜虾云吞面", "西多士", "冻柠茶", "菠萝咕咾肉"],
        "flavor": ["地道港味", "甜咸适口", "锅气很足", "奶茶茶味浓", "叉烧入味"],
        "scene": ["下班随便吃一顿", "周末和同事聚餐", "带外地朋友尝港味", "一个人来吃午饭"],
    },
    "tongguo": {
        "label": "老北京铜锅涮肉",
        "dishes": ["手切鲜羊肉", "麻酱烧饼", "羊蝎子", "冻豆腐", "大白菜", "手打虾滑", "糖蒜", "北冰洋"],
        "flavor": ["羊肉一点膻味都没有", "麻酱调得香", "清汤锅底最能吃出肉味", "烧饼外酥里软"],
        "scene": ["冬天约朋友暖身", "家庭聚餐", "同事团建", "带爸妈吃"],
    },
    "hangbang": {
        "label": "杭帮菜",
        "dishes": ["西湖醋鱼", "东坡肉", "龙井虾仁", "叫花鸡", "宋嫂鱼羹", "葱包桧", "片儿川", "桂花糖藕"],
        "flavor": ["酸甜适中", "虾仁很弹", "价格实在", "适合外地朋友", "味道家常"],
        "scene": ["招待外地朋友", "家庭聚会", "周末逛街顺便吃", "带长辈过节"],
    },
    "western": {
        "label": "西餐",
        "dishes": ["战斧牛排", "奶油培根意面", "惠灵顿牛排", "西班牙火腿", "提拉米苏", "凯撒沙拉", "南瓜浓汤", "红酒"],
        "flavor": ["牛排外焦里嫩", "酱汁很香", "摆盘好看", "甜品不腻", "环境适合拍照片"],
        "scene": ["纪念日约会", "生日请客", "求婚", "情侣晚餐"],
    },
    "haidilao": {
        "label": "川式火锅",
        "dishes": ["番茄锅底", "毛肚", "虾滑", "肥牛", "捞派豆花", "鸭血", "现切牛肉", "免费小食"],
        "flavor": ["服务是真的到位", "毛肚七上八下刚好", "番茄锅底可以直接喝", "小料台很丰富"],
        "scene": ["朋友聚会", "公司团建", "深夜宵夜", "带小孩吃"],
    },
    "kaoyu": {
        "label": "烤鱼",
        "dishes": ["蒜香烤鱼", "豆豉烤鱼", "青花椒烤鱼", "烤鱼配菜", "红糖冰粉", "酸梅汤", "炸藕条"],
        "flavor": ["鱼皮烤得脆", "蒜香很下饭", "配菜吸满了汤汁", "辣度可以选"],
        "scene": ["朋友小聚", "下班解压", "两个人吃", "周末聚餐"],
    },
    "rliao": {
        "label": "日料",
        "dishes": ["三文鱼刺身", "鳗鱼饭", "寿司拼盘", "天妇罗", "味增汤", "茶碗蒸", "玉子烧", "梅子酒"],
        "flavor": ["三文鱼很新鲜", "鳗鱼饭酱汁浓郁", "米饭是醋饭", "刺身切得厚"],
        "scene": ["一个人吃午饭", "情侣约会", "工作日简餐", "和朋友小酌"],
    },
    "yangxiezi": {
        "label": "羊蝎子火锅",
        "dishes": ["羊蝎子锅", "羊排", "手擀面", "麻酱", "糖蒜", "羊杂", "冻豆腐", "北冰洋"],
        "flavor": ["羊蝎子炖得软烂", "汤可以直接喝", "手擀面最后下锅最香", "分量很足"],
        "scene": ["冬天聚餐", "兄弟聚会", "下班喝一杯", "带家人吃"],
    },
    "ktv": {
        "label": "KTV",
        "dishes": ["包厢", "音响", "点歌系统", "果盘", "酒水套餐", "生日布置"],
        "flavor": ["音响效果不错", "包厢隔音好", "点歌系统很新", "果盘分量足"],
        "scene": ["公司团建", "生日聚会", "朋友K歌", "周末放松"],
    },
}

TITLE_TEMPLATES = [
    "{shop}探店｜{dish}真的绝了",
    "杭州{area}这家{label}，人均{price}吃到扶墙",
    "排队{mins}分钟才吃上的{shop}，到底值不值？",
    "和{who}来{shop}，{dish}是第一口惊喜",
    "{shop}的{dish}，我愿称为这一片的天花板",
    "踩雷还是真香？{shop}真实体验",
    "一个人吃{shop}是什么体验",
    "{shop}｜{scene}首选，人均{price}",
    "{label}控必看：{shop}点单攻略",
    "{shop}吃了{times}次，说说我的真实感受",
]

PARA_OPEN = [
    "周末被朋友拉着去了{shop}，说实话进门前没抱太大期待，结果打脸了。",
    "在{area}这边兜兜转转半天，最后选了{shop}，没想到成了近期最满意的一顿。",
    "刷到好多人推荐{shop}，这次终于排上队了，来说说真实感受。",
    "已经记不清是第几次来{shop}了，{scene}基本都选这里。",
    "下班路上饿得不行，就近进了{shop}，结果有点超出预期。",
    "朋友生日，选在{shop}，{scene}，整体体验说一下吧。",
]

PARA_DISH = [
    "先说{dish}，{flavor}，这个价位真的没什么可挑的。",
    "{dish}是这家的招牌，{flavor}，凉了会差点意思，一定要趁热。",
    "点了{dish}，{flavor}，分量比想象中足，两个人吃刚好。",
    "{dish}要重点夸一下，{flavor}，我连着夹了三筷子。",
    "唯一不太满意的是{dish}，{flavor}，可能那天师傅比较忙。",
]

PARA_ENV = [
    "环境方面，店面不算大但收拾得很干净，桌子之间留了距离，聊天不吵。",
    "店里人一直不少，饭点基本要等位，建议错峰来。",
    "装修风格挺有感觉，灯光偏暖，拍照出片。",
    "有包间也能坐散台，{scene}都合适。",
    "停车不太方便，周边是单行道，建议坐地铁过来。",
    "桌上有呼叫铃，服务员响应挺快。",
]

PARA_TIP = [
    "人均大概{price}，点套餐会划算一些，店里经常有优惠券。",
    "建议提前在点评上取号，周末现场等位要{mins}分钟左右。",
    "小提示：{dish}可以让他少放辣，能吃辣的可以加一档。",
    "结账的时候记得看看有没有券，能用的话能省十几块。",
    "营业到{close}，晚上时间比较宽裕。",
]

PARA_CLOSE = [
    "整体打分我给{score}分，还会再来。",
    "综合体验不错，{scene}推荐。",
    "味道在线，价格也合理，值得专门跑一趟。",
    "下次想试试没点到的{dish}。",
    "如果你也在纠结{area}吃什么，可以列入备选。",
]

NEGATIVE_OPEN = [
    "这家店是被朋友安利的，但这次体验说实话有点失望。",
    "冲着评分来的，结果和预期有差距，客观说几句。",
]

NEGATIVE_MID = [
    "等位等了快一个小时，进去之后上菜又慢，可体验感一下就下来了。",
    "点的{dish}偏咸，和服务员反馈了也没什么回应。",
    "人均{price}这个价位，服务和出品都没跟上，性价比一般。",
    "桌上有油渍，叫了两次才有人来擦。",
]

# 评论要按「知识」写，而不是一堆提问：
# 「求地址」这种句子对任何查询都像，会污染向量检索；
# 「上周去吃过，东坡肉不错，人均60」才是能被召回的有用信息。
COMMENT_TEMPLATES = [
    "上周去吃过，{dish}确实不错，人均{price}左右",
    "这家在{area}这边，环境挺好，就是饭点要排队，建议早点去",
    "点了{dish}，分量挺足的，两个人吃刚好",
    "位置在{area}，停车不太方便，建议坐地铁过来",
    "服务态度好，服务员会主动加水，体验不错",
    "价格比同商圈别家便宜一点，性价比高",
    "带爸妈去过一次，他们说口味合适，不辣",
    "店内有点吵，聊天得大声点，包间会好一些",
    "晚上八点后人最多，最好提前打电话订位",
    "{dish}凉了口感会差，记得趁热吃",
    "求具体地址，周末想去",
    "人均大概多少呀？",
    "这家要提前预约吗？",
    "{dish}是不是必点？",
    "券能用吗，怎么买划算",
    "请问最晚营业到几点",
]

WEEKDAY_WORDS = ["周末", "周五晚上", "工作日中午", "前天晚上", "上个月", "过年的时候"]

USER_IDS_MAX = 1000
NOW = datetime(2026, 11, 30, 20, 0, 0)


def sql_escape(text: str) -> str:
    """MySQL 字符串转义：反斜杠和单引号。"""
    return text.replace("\\", "\\\\").replace("'", "''")


def pick(rng: random.Random, seq):
    return seq[rng.randrange(len(seq))]


def build_blog(rng: random.Random, shop_id: int, seq: int) -> dict:
    cuisine_key, shop_name, area, price = SHOPS[shop_id]
    cuisine = CUISINE[cuisine_key]
    label = cuisine["label"]
    dishes = cuisine["dishes"]
    mins = rng.choice([5, 10, 20, 30, 45, 60, 90])
    who = rng.choice(["女朋友", "同事", "大学室友", "家人", "闺蜜"])
    times = rng.choice(["三", "四", "五", "无数"])
    dish = pick(rng, dishes)
    dish2 = pick(rng, [d for d in dishes if d != dish] or dishes)
    scene = pick(rng, cuisine["scene"])
    close = rng.choice(["22:00", "21:30", "凌晨两点", "24:00"])

    fmt = {
        "shop": shop_name, "label": label, "area": area, "price": price,
        "mins": mins, "who": who, "times": times, "dish": dish, "dish2": dish2,
        "scene": scene, "close": close, "score": rng.choice([4.0, 4.2, 4.5, 4.6, 4.8, 5.0]),
        "flavor": pick(rng, cuisine["flavor"]),
    }

    title = pick(rng, TITLE_TEMPLATES).format(**fmt)

    # 15% 中评/踩雷，保证检索评测里有负例
    negative = rng.random() < 0.15
    paras = []
    if negative:
        paras.append(pick(rng, NEGATIVE_OPEN))
        paras.append(pick(rng, NEGATIVE_MID).format(**fmt))
        paras.append(pick(rng, PARA_ENV).format(**fmt))
        paras.append("优点也不是没有，{dish}还是可以的，{flavor}。".format(**fmt))
    else:
        paras.append(pick(rng, PARA_OPEN).format(**fmt))
        paras.append(pick(rng, PARA_DISH).format(**fmt))
        paras.append(pick(rng, PARA_DISH).format(**{**fmt, "dish": dish2}))
        paras.append(pick(rng, PARA_ENV).format(**fmt))
        paras.append(pick(rng, PARA_TIP).format(**fmt))
        paras.append(pick(rng, PARA_CLOSE).format(**fmt))

    content = "<br>".join(paras)
    # 表结构是 varchar(2048)，留出余量
    if len(content) > 1900:
        content = content[:1900]

    liked = rng.randint(0, 800) if not negative else rng.randint(0, 30)
    created = NOW - timedelta(days=rng.randint(0, 700), hours=rng.randint(0, 23))

    return {
        "id": BLOG_ID_START + seq,
        "shop_id": shop_id,
        "user_id": rng.randint(1, USER_IDS_MAX),
        "title": title[:250],
        "content": content,
        "liked": liked,
        "create_time": created.strftime("%Y-%m-%d %H:%M:%S"),
    }


def build_comments(rng: random.Random, blog: dict, start_id: int) -> list[dict]:
    count = rng.randint(*COMMENT_PER_BLOG)
    cuisine_key, shop_name, area, price = SHOPS[blog["shop_id"]]
    results = []
    for offset in range(count):
        template = pick(rng, COMMENT_TEMPLATES)
        dish = pick(rng, CUISINE[cuisine_key]["dishes"])
        text = template.format(dish=dish, shop=shop_name, area=area, price=price)
        created = datetime.strptime(blog["create_time"], "%Y-%m-%d %H:%M:%S") + timedelta(
            days=rng.randint(0, 20), hours=rng.randint(0, 23)
        )
        results.append({
            "id": start_id + offset,
            "user_id": rng.randint(1, USER_IDS_MAX),
            "blog_id": blog["id"],
            "content": text[:250],
            "liked": rng.randint(0, 60),
            # 5% 被举报，验证灌库时会过滤掉
            "status": 1 if rng.random() < 0.05 else 0,
            "create_time": created.strftime("%Y-%m-%d %H:%M:%S"),
        })
    return results


VOUCHER_TEMPLATES = [
    ("{n}元代金券", "周一至周日均可使用", "全场通用\\n无需预约\\n不兑现、不找零\\n仅限堂食", 0),
    ("{n}元双人套餐", "含招牌菜一份 +主食两份+饮品两杯", "仅限堂食\\n可与会员折扣同时使用\\n节假日通用", 0),
    ("{n}元代金券秒杀", "限量抢购，先到先得", "全场通用\\n每人限购1张\\n不与其他优惠同享", 1),
    ("午市{n}元套餐", "11:00-14:00 使用", "仅限周一至周五午市\\n需提前预约", 0),
    ("{n}元单人餐", "招牌主食 + 小食 + 饮品", "仅限堂食\\n不可叠加使用", 0),
]


def build_vouchers(rng: random.Random) -> list[dict]:
    """每家店 2~3 张券，其中一张是秒杀券。"""
    results = []
    vid = VOUCHER_ID_START
    for shop_id, (cuisine_key, shop_name, _area, _price) in SHOPS.items():
        count = 3 if cuisine_key != "ktv" else 2
        for i in range(count):
            # 每家店的第一张固定是秒杀券：Phase 4 的秒杀链路可以随便挑一家店演示
            if i == 0:
                template = VOUCHER_TEMPLATES[2]
            else:
                template = VOUCHER_TEMPLATES[(i + shop_id) % len(VOUCHER_TEMPLATES)]
            actual = rng.choice([50, 80, 100, 128, 150, 200, 300])
            pay = int(actual * rng.uniform(0.78, 0.95))
            title, sub, rules, vtype = template
            results.append({
                "id": vid,
                "shop_id": shop_id,
                "title": title.format(n=actual),
                "sub_title": sub,
                "rules": rules,
                "pay_value": pay * 100,
                "actual_value": actual * 100,
                "type": vtype,
                "status": 1,
                "stock": rng.randint(20, 500) if vtype == 1 else None,
            })
            vid += 1
    return results


def main() -> None:
    rng = random.Random(SEED)

    # 按权重把笔记分配到各店
    shop_pool = []
    for shop_id, weight in BLOG_WEIGHTS.items():
        shop_pool.extend([shop_id] * weight)
    rng.shuffle(shop_pool)
    shop_pool = shop_pool[:BLOG_COUNT]

    blogs = [build_blog(rng, shop_id, idx) for idx, shop_id in enumerate(shop_pool)]

    comments = []
    next_comment_id = COMMENT_ID_START
    for blog in blogs:
        batch = build_comments(rng, blog, next_comment_id)
        comments.extend(batch)
        next_comment_id += len(batch)

    vouchers = build_vouchers(rng)

    lines = [
        "-- 由 generate_seed.py 自动生成，请勿手工编辑",
        f"-- 笔记 {len(blogs)} 篇 / 评论 {len(comments)} 条 / 券 {len(vouchers)} 张",
        "SET NAMES utf8mb4;",
        "",
        "-- 清理旧演示数据（只删本脚本生成的 id 段）",
        f"DELETE FROM tb_blog WHERE id >= {BLOG_ID_START};",
        f"DELETE FROM tb_blog_comments WHERE id >= {COMMENT_ID_START};",
        f"DELETE FROM tb_voucher WHERE id >= {VOUCHER_ID_START};",
        f"DELETE FROM tb_seckill_voucher WHERE voucher_id >= {VOUCHER_ID_START};",
        "",
    ]

    for blog in blogs:
        lines.append(
            "INSERT INTO tb_blog (id, shop_id, user_id, title, images, content, liked, comments, create_time, update_time) VALUES "
            f"({blog['id']}, {blog['shop_id']}, {blog['user_id']}, "
            f"'{sql_escape(blog['title'])}', '/imgs/blogs/demo.jpg', "
            f"'{sql_escape(blog['content'])}', {blog['liked']}, 0, "
            f"'{blog['create_time']}', '{blog['create_time']}');"
        )

    for comment in comments:
        lines.append(
            "INSERT INTO tb_blog_comments (id, user_id, blog_id, parent_id, answer_id, content, liked, status, create_time, update_time) VALUES "
            f"({comment['id']}, {comment['user_id']}, {comment['blog_id']}, 0, 0, "
            f"'{sql_escape(comment['content'])}', {comment['liked']}, {comment['status']}, "
            f"'{comment['create_time']}', '{comment['create_time']}');"
        )

    for voucher in vouchers:
        lines.append(
            "INSERT INTO tb_voucher (id, shop_id, title, sub_title, rules, pay_value, actual_value, type, status, create_time, update_time) VALUES "
            f"({voucher['id']}, {voucher['shop_id']}, '{sql_escape(voucher['title'])}', "
            f"'{sql_escape(voucher['sub_title'])}', '{sql_escape(voucher['rules'])}', "
            f"{voucher['pay_value']}, {voucher['actual_value']}, {voucher['type']}, 1, NOW(), NOW());"
        )
        if voucher["type"] == 1:
            lines.append(
                "INSERT INTO tb_seckill_voucher (voucher_id, stock, begin_time, end_time, create_time, update_time) VALUES "
                f"({voucher['id']}, {voucher['stock']}, '2026-01-01 00:00:00', '2027-12-31 23:59:59', NOW(), NOW());"
            )

    OUT.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"已生成 {OUT}")
    print(f"笔记 {len(blogs)} 篇 / 评论 {len(comments)} 条 / 券 {len(vouchers)} 张")


if __name__ == "__main__":
    main()
