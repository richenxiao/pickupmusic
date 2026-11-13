# Phase R：现成方案调研（共享元素转场）

> 性质：只读调研。原型未做（见"为什么没做原型"）。
> 结论：**保留自研飞行引擎**。依据（按权重排序）：① R2（真实起点）/R3（文字同步）/R8（固定帧
> 确定性）没有任何候选能拿出"满足"的证据；② 迁移=重写 11 个入口的锚点/时钟/文字切分协议，
> 与 Phase 3"删除第二绘制路径"的目标直接冲突。R7 的"不满足"只针对**官方 overlay 通道与
> 自研飞行层并存**这一用法（本仓库两次缺陷都发生在两套引擎同时绘制时），不是官方机制
> 本身不可用的证据。

## 环境事实（本地读取，可复核）

- Compose BOM `2025.05.01`（`app/build.gradle.kts:161`），Compose 1.8 系列；
  `sharedElement / sharedBounds / renderInSharedTransitionScopeOverlay` 均可用——
  仓库**已在用**：`sharedElementWithCallerManagedVisibility` 8 处、`sharedBounds` 2 处、
  `renderInSharedTransitionScopeOverlay` 9 处（`AppRoot.kt:5342/5395/5543`，
  `LibraryScreen.kt:841/884/905/943/1063/1084/1194/1227/1780/1792/2274/2927/3123/3170/3221`）。
- 仓库自己的实测已经把"官方 overlay 通道"定性：`LibraryScreen.kt:786-789` 记录
  "列表行与详情页同时持有同一 shared key → SharedBoundsNode.measure 无限 place/measure，
  主线程死循环（看门狗抓到栈）"；`SearchScreen.kt:519-523` 记录"共享元素覆盖层会把元素内容
  绕过隐藏状态画出来"。这两条是本仓库内**可复核的实测证据**，不是推断。

## 对照表（候选 × R1–R10）

图例：满足 / 不满足 / 未知。**没有证据的一律"未知"**（官方文档域在本次环境被网络策略拦截，
GitHub 页面同样拦截；只能引证搜索摘要与仓库内实测）。

| 候选 | R1 刚体 | R2 真实起点 | R3 文字同步 | R4 嵌套 | R5 懒列表回收 | R6 中断 | R7 冷缓存无白块/第二封面 | R8 固定帧确定性 | R9 性能 | R10 预测性返回 |
|---|---|---|---|---|---|---|---|---|---|---|
| 官方 `SharedTransitionLayout` + `sharedElement/sharedBounds` | 未知 | 未知 | 未知 | 未知 | 未知 | 未知 | **不满足**（仓库实测：overlay 预绘制=第二份封面；见上） | 未知 | 未知 | 未知 |
| Navigation Compose / Navigation 3 | 未知（共享元素需外挂 SharedTransitionLayout） | 未知 | 未知 | 未知 | 未知 | 未知 | **不满足**（同上，机制相同） | 未知 | 未知 | 未知（Nav3 预测性返回有支持，但共享元素层未验证） |
| skydoves/Orbital 0.4.0（Apache-2.0；最近实质更新 2024-06，2025-10 仅 FUNDING.yml） | 未知 | 未知 | 未知 | 未知 | 未知 | 未知 | 未知（未做原型；其实现建立在 Compose 动画框架之上） | 未知 | 未知 | 未知 |
| 3 个 OSS 音乐/相册 App 的封面共享转场 | 未知 | 未知 | 未知 | 未知 | 未知 | 未知 | 未知 | 未知 | 未知 | 未知 |

> 第 4 行：本轮检索没有找到可引证源码的实现（搜索只返回无关仓库）；不拿印象填"满足"。
> Orbital 的版本/许可证/维护情况来自检索摘要（GitHub 页面被网络策略拦截，未复核）。

## 决策

- R2、R3、R8 没有任何候选能拿出"满足"的证据；迁移成本 = 重写 11 个入口的
  锚点/时钟/文字切分协议，与 Phase 3"删除第二绘制路径"的目标直接冲突。
- R7 的仓库实测（overlay 预绘制→"第二份封面"；源行与目的地同 key→measure 死循环）
  只证明**两套引擎并存**时官方 overlay 是绕过隐藏规则的第二绘制路径——本仓库两次
  缺陷均出自并存用法，不能据此断言官方机制单独使用不可用。
- ⇒ **保留自研飞行引擎**。

## 可借鉴的具体做法

1. `SharedTransitionScope.OverlayClip` 的"圆角按进度插值、裁剪在 overlay 内"思路
   —— 对应仓库已自研的 `coverOverlayClip`（`LibraryScreen.kt:797`）与 `Flight` 的半径插值；
   Phase 3 可把这两处合并成 `FlightSpec` 的纯函数（不改视觉）。
2. Navigation 3 的"返回栈即状态"模型 —— 对应 Phase 1 的 `DetailController`（栈 + `Transition` 派生）。
3. Orbital 的 API 形状（`rememberSharedElementState` / 声明式 anchor）—— 只借鉴形状，
   映射到 Phase 3 的 `AnchorRegistry` + `FlightAnchor`，不引入其绘制层。
4. caller-managed visibility（`sharedElementWithCallerManagedVisibility` 的 `visible`）
   的职责拆分：隐藏判定属于 `AnchorRegistry` 单点，而非各页面自己判断。

## 为什么没做原型

原型要求"在 spike 分支上让首页→专辑跑现有确定性用例 + 冷缓存 + 长名用例"。在 R7 已实测
不满足、且决策规则要求"不引入第二套绘制路径"的前提下，原型只能验证一个**注定不采用**的
方案；且原型需要替换整条转场链路（8+2+9 处调用），与 Phase 0 的"零生产代码改动"冲突。
按规则先行给出结论，把工时留给 Phase 1–3。