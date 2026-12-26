-- 版本：V017（团队统一号段，2026-12-24 由 PO 批准顺延；原 drafts/V006__m02_m03_item.sql；
--       因 C 占用 V015、D 占用 V016，B 从 V017 起顺延）
-- 所属模块：M02 商品（B）、M03 检索与收藏（B）
-- 用途：创建 item、item_image、favorite 三张表，仅供 M02/M03 使用。
-- 边界：category 由 M08（E）维护、user 由 M01（A）维护，本脚本不建表、不建物理外键，
--       跨模块只通过 Service 契约调用，因此 seller_id / category_id 仅作逻辑引用。
-- 精度：时间字段统一 DATETIME(6)，与 A 的迁移保持一致。
-- 执行：空库按 V001 → V010 → V011 → V013 → V014 → V015（M09）→ V016（M09 维护）→ V017 → V018 → V019 顺序执行；
--       已共享的迁移不得回写。建表使用 IF NOT EXISTS，兼容此前手动跑过 drafts 脚本的环境。
-- 回滚：DROP TABLE favorite; DROP TABLE item_image; DROP TABLE item;
-- 字段依据：SRS V1.4 §5.2（商品三态、成色 1~4、描述不超过 1000 字）；
--           off_shelf_source / reject_reason 支撑 BR-P1-02-03「卖家可查看下架原因」
--           与 FR-P1-05-04「按下架来源区分详情可见性」

CREATE TABLE IF NOT EXISTS item (
  id               BIGINT         NOT NULL AUTO_INCREMENT,
  seller_id        BIGINT         NOT NULL COMMENT '发布者，逻辑引用 A 的 user.id',
  category_id      BIGINT         NOT NULL COMMENT '逻辑引用 E 的 category.id',
  title            VARCHAR(40)    NOT NULL,
  price            DECIMAL(10, 2) NOT NULL,
  `condition`      TINYINT        NOT NULL COMMENT '1 全新 / 2 几乎全新 / 3 轻微使用痕迹 / 4 明显使用痕迹',
  description      TEXT           NULL,
  status           VARCHAR(16)    NOT NULL DEFAULT 'on_sale' COMMENT 'on_sale / sold / off_shelf',
  audit_status     VARCHAR(16)    NOT NULL DEFAULT 'pending' COMMENT 'pending / approved / rejected',
  off_shelf_source VARCHAR(16)    NULL COMMENT 'seller / admin',
  reject_reason    VARCHAR(200)   NULL,
  created_at       DATETIME(6)    NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at       DATETIME(6)    NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  KEY idx_status_created (status, created_at, id),
  KEY idx_category_status_price (category_id, status, price),
  KEY idx_seller_status (seller_id, status),
  KEY idx_audit_status (audit_status, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商品';

CREATE TABLE IF NOT EXISTS item_image (
  id         BIGINT       NOT NULL AUTO_INCREMENT,
  item_id    BIGINT       NOT NULL,
  url        VARCHAR(255) NOT NULL COMMENT '相对 URL，形如 /uploads/202612/xxx.jpg',
  sort_no    INT          NOT NULL DEFAULT 0,
  is_cover   TINYINT(1)   NOT NULL DEFAULT 0,
  created_at DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  KEY idx_item_sort (item_id, sort_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商品图片';

CREATE TABLE IF NOT EXISTS favorite (
  id         BIGINT      NOT NULL AUTO_INCREMENT,
  user_id    BIGINT      NOT NULL COMMENT '逻辑引用 A 的 user.id',
  item_id    BIGINT      NOT NULL COMMENT '逻辑引用 M02 的 item.id',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_item (user_id, item_id),
  KEY idx_item (item_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商品收藏';