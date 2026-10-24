# akochan 外部 AI 引擎（akochan 流派依赖）

本目录存放麻将模块「akochan流」（`RichiTableState.aiFlows` 索引 7）所依赖的外部引擎发行包，随仓库分发以便玩家免编译使用。

## 压缩包

- `akochan-engine-windows-x64.zip` — Windows x64 预编译 akochan 引擎
  - 来源：[Equim-chan/mjai-reviewer v0.7.1](https://github.com/Equim-chan/mjai-reviewer/releases/tag/v0.7.1)（原 akochan-reviewer，发布包内嵌 akochan 引擎；引擎源码：[critter-mj/akochan](https://github.com/critter-mj/akochan)，Apache-2.0）
  - 内容：`system.exe`（pipe 模式入口）、`ai.dll` 与 MinGW 运行库、`params/`（训练参数）、`tactics.json`（战术配置）、`LICENSE`

## 风格预设（可选）

tactics.json 有两个风格杠杆：`jun_pt`（顺位点间距，越宽越重视顺位 → 领先时更防守）、
`tsumo_num_ratio`（估计对局长度，越小越激进）、`use_ori_exp_at_dp_fuuro`（鸣牌时是否计入防守期望，
false = 鸣牌更积极）。本目录附带两套预设，与默认 tactics.json 三选一：

- `tactics_aggressive.json` —— 鸣牌积极、少防守（jun_pt 压平 + ratio 0.8 + 副露不计防守）
- `tactics_defensive.json` —— 重视顺位、倾向弃和（jun_pt 拉宽 + ratio 1.2）

切换方式：把想用的文件内容覆盖到 `config/richi/akochan/tactics.json`，或修改
`config.json` 的 `tacticsPath` 指向对应文件，重启游戏生效。

## 各流派独立权重

引擎可用时，**所有** AI 座位（不止 akochan 流派）都由 akochan 决策，每个流派（风格）
优先使用自己的权重文件 `tactics_s<流派索引>.json`，不存在则回落 `tacticsPath` 默认值。
随仓库附带 7 个预设（按流派性格套用上面的风格参数）：

| 文件 | 流派 | 性格 |
|---|---|---|
| `tactics_s0.json` | 0 一般流（乘黄） | 默认 |
| `tactics_s1.json` | 1 野猪流（落红） | 激进 |
| `tactics_s2.json` | 2 门清流（苔叶兽） | 稳健 |
| `tactics_s3.json` | 3 御无双（文鳐） | 默认 |
| `tactics_s4.json` | 4 魂天流（狛犬/凶兽/黯忿） | 稳健 |
| `tactics_s5.json` | 5 闪电流（月蛾） | 激进 |
| `tactics_s6.json` | 6 鬼神境（Murmol NPC） | 默认 |

想改某流派性格：用 aggressive/defensive 预设内容覆盖对应的 `tactics_s*.json`，重启生效。
akochan 流派（7）恒用 `tacticsPath` 指向的默认文件。**村民形象例外**：恒用原 AI，不接外部引擎（随机形象抽到村民同样生效）。

## 安装方法

解压 zip 全部内容至游戏实例的 `config/richi/akochan/` 目录（保持目录结构），确保该目录下存在：

```
config/richi/akochan/
├── system.exe  ai.dll  libgcc_s_seh-1.dll  libgomp-1.dll
├── libstdc++-6.dll  libwinpthread-1.dll
├── params/
└── tactics.json
```

首次运行后 mod 会生成 `config.json`（可配置 `exePath`/`tacticsPath`/`enabled`/`decisionTimeoutMs`），相对路径均按 `config/richi/akochan/` 解析。`tactics_*.json` 流派权重预设已内置于 mod jar，首次使用时自动提取到该目录（已存在则不覆盖）。

## 游戏内使用

创建 AI 座位时形象选「人类」、名字填 `akochan`（不区分大小写）即触发流派 7；未安装引擎时自动回落本地 AI，不影响对局。

检查命令：`/murmol mahjong akochan status`
