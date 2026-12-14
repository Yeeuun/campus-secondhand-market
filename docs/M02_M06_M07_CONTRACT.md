# M02/M03 与 M06/M07 对接说明

面向 D（M06 评价、M07 举报）的联调文档。B 侧代码在 `lyj` 分支，当前最新提交可向 B 负责人索取。

## 一、分支现状

`lzy` 分支基于 `main` 骨架开发，**不包含 B 与 A 的新代码**，因此 D 侧定义的 `ImagePort`、`OrderPort`、`TargetPort` 与 B/A 的接口目前是各自独立设计的，需要在合并后补适配。本文档列出需要对齐的四处。

## 二、B 提供给 D 的契约

### 2.1 商品存在性查询（M07 举报用）

```java
public interface ItemQueryPort {
    /** 在售 / 已售 / 已下架；商品不存在返回 null。 */
    String findStatus(Long itemId);
}
```

用于 `TargetPort.validate(reporterId, "item", targetId, orderId)` 的目标校验：`findStatus` 返回 `null` 即为不存在，可直接报 `TARGET_NOT_FOUND`。

如果举报还需要商品的卖家、标题等信息（例如写审计记录），请告知，B 可以补一个 `findSummary(itemId)`，不要直接查 `item` 表。

### 2.2 商品详情评价区（M06 评价展示用）

```java
public interface ReviewQueryPort {
    List<ReviewView> listByItem(Long itemId, int limit);

    record ReviewView(
            String reviewerNickname,
            String level,              // good / medium / bad
            String content,
            LocalDateTime createdAt,
            Boolean autoDefault        // 系统自动好评
    ) {}
}
```

B 的 `GET /api/v1/items/{id}` 详情响应里 `reviews` 字段来自这个端口。**目前 D 未实现，详情页评价区会显示「评价暂不可用」**（`reviewsAvailable=false`）。

B 侧对空实现是降级处理，不会报错，补上实现即自动生效。

## 三、需要 D 处理的四处

### 3.1 图片 URL 正则与 B 的上传路径不兼容（阻断级）

B 的上传服务返回的路径带月份子目录：

```
/uploads/202612/3f8a2b91c4d54e6f9a0b1c2d3e4f5a6b.jpg
```

而 `ReviewService` 当前的校验是：

```java
"/uploads/[A-Za-z0-9_-]+\\.(jpg|jpeg|png)"
```

该正则不允许 `/`，会导致：

- B 上传的商品图片被评价接口判为非法
- **D 自己通过 `usage=review` 上传的返图同样被自己拒绝**

建议改为：

```java
"/uploads/\\d{6}/[A-Za-z0-9_-]+\\.(jpg|jpeg|png)"
```

如果希望兼容以后可能出现的无月份目录路径，可用：

```java
"/uploads/(\\d{6}/)?[A-Za-z0-9_-]+\\.(jpg|jpeg|png)"
```

B 侧不会改动路径格式：`item_image.url` 中的存量数据已经是这个形态。

### 3.2 需要实现 `ReviewQueryPort`

`ReviewService.list(itemId, userId, page, size)` 是分页双向查询，签名为 B 所需的不同，需要一个适配 Bean：

```java
@Component
public class ReviewQueryAdapter implements ReviewQueryPort {

    private final JdbcReviewRepository reviews;
    private final UserQueryPort users;   // A 提供，见 3.4

    @Override
    public List<ReviewView> listByItem(Long itemId, int limit) {
        return reviews.list(itemId, null, Math.min(limit, 50), 0).items().stream()
                .map(review -> new ReviewView(
                        users.nicknameOf(review.fromUserId()),
                        review.level(),
                        review.content(),
                        review.createdAt(),
                        review.isAutoGood()))
                .toList();
    }
}
```

说明：

- B 传入的 `limit` 已做上限保护，D 侧再截断一次没有副作用
- `content` 为空且 `autoDefault=true` 的是系统自动好评，B 前端会渲染为「默认好评」
- B 不要求按时间倒序以外的排序

### 3.3 `ImagePort.requireOwnedReviewImages` 缺少数据源

当前定义：

```java
void requireOwnedReviewImages(long ownerId, List<String> urls);
```

需要「该 URL 由该用户上传且 `usage=review`」的查询能力，但 B 的 `UploadService` **只落盘并返回 URL，不记录归属与用途**，也没有上传记录表。因此这个接口现在无处实现。

按团队分工，上传是公共能力（由 A 的 `common.UploadStorage` 统一），建议：

1. A 在上传时写入记录（`owner_id`、`usage`、`url`、`created_at`）
2. `ImagePort` 的实现由 A 或 D 写在集成层，B 不参与

在记录表落地之前，建议 `ReviewService` 暂时只校验 URL 格式与去重，**不要跳过归属校验上线**——返图归属是可被滥用的入口。

### 3.4 评价昵称需要 M01 能力

`ReviewView.reviewerNickname` 需要用户昵称，但 `Review` 实体只有 `fromUserId`，没有昵称。D 需要 A 的 M01 查询能力（例如 `UserQueryPort.nicknameOf(userId)`），**不要直接查 `user` 表**（团队规范禁止跨模块读写他人表）。

如果没有昵称，可以返回空字符串，B 前端会显示「匿名用户」。

## 四、B 会传给 D 的数据

| 场景 | B 侧行为 |
|---|---|
| 商品详情 | 调 `ReviewQueryPort.listByItem(itemId, 5)`，只取前 5 条 |
| 商品已售 | 卖家的评价仍展示；买家是否可见由 B 的可见性矩阵控制，D 不需要判断 |
| 商品下架 | 自主下架时评价区隐藏（基础详情模式），D 无需处理 |

## 五、合并注意事项

`lzy` 与 `integration/abc` 的 `common` 包不一致：

| integration/abc | lzy |
|---|---|
| `ApiResponse`、`GlobalExceptionHandler`、`ContentRiskPolicy`、`UploadStorage` | `ApiResponse`、`GlobalExceptionHandler`、`BusinessException`、`Page`、`Validation` |

`ApiResponse` 与 `GlobalExceptionHandler` 两边都有且实现不同，合并时会冲突；`BusinessException`、`Page`、`Validation` 与 A 的公共类职责重叠。`common` 包由 A 统一维护，建议 D 在合并前先与 A 确认最终采用哪一套异常与分页模型，避免 B 的异常处理跟着改两遍。

B 侧使用的错误响应结构是 `ApiResponse.error(code, message)`，与 `integration/abc` 一致。

## 六、建议的推进顺序

| 顺序 | 事项 | 归属 |
|---|---|---|
| 1 | 修正图片 URL 正则（改完 D 自己就能测通返图） | D |
| 2 | 实现 `ReviewQueryPort` 与 `TargetPort` 适配 | D |
| 3 | 上传记录表与 `ImagePort` 实现 | A 定方案，D 或 A 实现 |
| 4 | `common` 包统一、分支合并 | A |

B 侧当前不需要改动代码；上述完成后，B 的商品详情会自动展示评价，M07 举报也能校验商品目标。

## 七、联调验证点

| 验证项 | 预期 |
|---|---|
| 详情页评价区 | 有评价时展示昵称、等级、内容、时间；无评价显示「暂无评价」 |
| 自动好评 | `autoDefault=true` 且内容为空时显示「默认好评」 |
| 返图上传 | `usage=review` 上传成功，返回 `/uploads/yyyyMM/xxx.jpg`，提交评价时通过校验 |
| 越权返图 | 用他人上传的 URL 提交评价 → 400/403 |
| 举报商品 | 举报不存在的商品 → `TARGET_NOT_FOUND`；举报在售/已售/已下架商品均成功 |
