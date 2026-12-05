# Water Measure / 趣味量水

量水解谜小游戏：拖拽水缸与杯子互相倒水，把数学推演过程逐步记录下来。

## 技术栈

- Node.js v18.20.4
- Vite ^6.0.0
- Vue ^3.5.13
- Vue Router ^4.6.5

## 运行

1. `nvm install v18.20.4`
2. `nvm use v18.20.4`
3. `npm install`
4. `npm run dev`

## 目录

```
public/gd.json          固定配置：totalLevels / pageSize / lang / supportedLangs
src/main.js             入口：读配置 → 初始化语言与关卡 → 挂载
src/router/index.js     路由：/hub、/level/:id、/settings、/help
src/pages/              页面：LevelHub（总览）、WaterLabGame（关卡）、Settings、Help
src/store/gameStore.js  关卡生成、通关记录、游玩进度（localStorage + dev 存档接口）
src/i18n/index.js       中英文案
src/config/appConfig.js gd.json 读取与校验
src/utils/puzzleEngine.js 关卡生成与最短步数（BFS）
src/assets/styles/global.css 设计系统与公共样式
```

## 数据存放

- `localStorage`
  - `water_puzzle_records_v3`：每关通关步数（bestSteps / lastSteps / clears）
  - `water_puzzle_progress_v1`：`lastAttemptedId`（最后进入过的关卡，供「继续」按钮定位）
- `records/water_puzzle_records.json`（`npm run dev` 时由 vite 插件创建）
  - 同步保存 `records` 与 `progress`，可直接查看或手改
