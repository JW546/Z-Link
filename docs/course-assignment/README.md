# 智通无阻 Z-Link｜课程作业

按老师示例组织为功能 → 技术 → 服务（模块）→ 调用 → 接口 → 数据；右侧补充工程结构、编码规范和验收清单。

## 阅读入口

- [高清总图](exports/00-overview.png) / [可编辑总图 SVG](exports/00-overview.svg)

- [事实与代码行号](FACTS.md)

- [完整 API 文档](API.md)

SVG 可用 Inkscape / Illustrator 或浏览器打开；各框、文本、箭头均可编辑。PNG 分图 1600×1100，总图 3200×6600。总图适合定位，阅读细节请打开分图。

## 分图

- [01-function PNG](exports/01-function.png) / [SVG](exports/01-function.svg)

- [02-technology PNG](exports/02-technology.png) / [SVG](exports/02-technology.svg)

- [03-modules PNG](exports/03-modules.png) / [SVG](exports/03-modules.svg)

- [04-calls PNG](exports/04-calls.png) / [SVG](exports/04-calls.svg)

- [05-api PNG](exports/05-api.png) / [SVG](exports/05-api.svg)

- [06-data PNG](exports/06-data.png) / [SVG](exports/06-data.svg)

- [07-structure PNG](exports/07-structure.png) / [SVG](exports/07-structure.svg)

- [08-conventions PNG](exports/08-conventions.png) / [SVG](exports/08-conventions.svg)

- [09-acceptance PNG](exports/09-acceptance.png) / [SVG](exports/09-acceptance.svg)

## 重建与验收

在项目根目录执行 `python docs/course-assignment/source/build_assignment.py`。依赖 Python + Pillow 和 Windows 微软雅黑字体。

文档制作没有修改业务功能，因此未新增或运行业务测试。生成器校验全部注册接口、模块映射与 XML 完整性；业务复验命令：`powershell -NoProfile -ExecutionPolicy Bypass -File tools/test_baseline.ps1`，前端在 frontend 下执行 `npm run build`。

物理数据库缺失、实机验证缺失均已显式标注。图中 API 摘要不是完整的 OpenAPI schema，完整源码合同在 API.md 中。