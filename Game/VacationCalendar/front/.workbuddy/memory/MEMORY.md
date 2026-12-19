# VacationCalendar/front 项目记忆

## 产品与定位
- 产品名“休瞰 LEAVE PULSE”，面向团队负责人的休假决策台；核心不是装饰性日历，而是任意时点的休假分布、人力缺口与审批依据。
- 两个主视图：团队日历（默认）与休假记录；顶部“新建计划”全局可用。

## 技术栈与约束
- Vue 3.5（`<script setup>`）+ Vite 6 + Element Plus（全量引入，zh-cn）+ ECharts 5（按需 `echarts/core`）+ `@fontsource-variable/manrope`。
- 纯前端演示，无后端；所有修改保存在内存，刷新重置。演示日期以打开当天为锚点由 `buildSeedLeaves` 动态生成。
- 工程在 `front/` 根目录，`base: './'`，构建输出 `dist/`；`vite.config.js` 将依赖拆分为 vendor-vue / vendor-element / vendor-echarts。

## 关键口径（改动前先看）
- 计入在岗统计：仅 `approved`（已批准）与 `completed`（已休完）；`pending` 仅在预演时临时计入；`rejected` 不显示在日历且不计入统计。
- 缺口判定：团队在岗 < 11，或任一组低于底线（product 2 / frontend 3 / backend 3 / qa 2）；`buildAlerts` 将已确定缺口按规则合并连续日期，并生成待审批风险项。
- 工作天数：周一至周五折算；日期区间可跨周末，色条按自然日跨度渲染，标签“N天”为折算工作日。
- CSV 导出带 UTF-8 BOM；关键词搜索覆盖姓名、岗位、组别、类型、状态、事由、交接、审批人与日期。

## 代码地图
- `src/data/team.js`：TEAM / GROUPS / EMPLOYEES / LEAVE_TYPES / MIN_STAFF / buildSeedLeaves。
- `src/utils/leaveEngine.js`：computeDay、evaluatePendingRisk、buildAlerts、getRiskDates、buildMonthStats、STATUS_META。
- `src/App.vue`：状态中心（leaves、monthDate、focus、decision 等）、审批 / 驳回 / 新建 / 导出、KPI 汇总。
- 组件：TopBar、KpiStrip、TimelineCalendar、AlertPanel、ApprovalQueue、WaterLevelChart、LeaveMixCard、LeaveDetailDrawer、DecisionModal、NewLeaveDialog、RecordsView。
- `src/styles/base.css`：设计变量、面板 / 按钮 / 头像 / 状态标签、Element Plus 覆写、tooltip 与动效。

## 坑与约定
- 审批弹窗用自建 `DecisionModal`，不要换回 `ElMessageBox`（当前依赖版本下曾出现覆盖层空白）。
- 切 Tab 必须先 `window.scrollTo(0, 0)` 再换视图，否则移动端会因可视视口偏移显示空白。
- 审批 / 驳回入口参数兼容“记录对象或 id”。
- 演示数据修改后需保持日期与工作日自洽，并复核：已确定缺口 4 天（后端 12/21–23、前端 12/25），待审批 3 件均会加剧缺口（陆知行、周予安、秦朗）。
- 本项目环境沙箱里从 F 盘直接执行 `node_modules/@esbuild/win32-x64/esbuild.exe` 返回 5；本地验证 `npm run dev/build` 时若遇 esbuild 启动失败，可将其复制到临时目录并以 `ESBUILD_BINARY_PATH` 指向该副本运行。
