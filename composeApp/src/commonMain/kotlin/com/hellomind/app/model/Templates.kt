package com.hellomind.app.model

data class TemplateInfo(
    val id: String,
    val name: String,
    val desc: String,
    val category: String,
    val structure: StructureType,
    val themeId: String,
    val build: () -> Sheet
)

private fun n(
    title: String,
    vararg children: Topic,
    note: String = "",
    markers: List<String> = emptyList(),
    labels: List<String> = emptyList(),
    link: String = ""
): Topic = topic(title = title, note = note, labels = labels, markers = markers, hyperlink = link, children = children.toList())

private fun sheet(
    title: String,
    structure: StructureType,
    themeId: String,
    root: Topic,
    relationships: List<Relationship> = emptyList(),
    summaries: List<Summary> = emptyList(),
    boundaries: List<Boundary> = emptyList()
): Sheet = Sheet(
    id = Ids.next("s"), title = title, root = root, structure = structure, themeId = themeId,
    relationships = relationships, summaries = summaries, boundaries = boundaries
)

fun blankSheet(structure: StructureType = StructureType.MINDMAP, themeId: String = "aurora"): Sheet {
    val root = n(
        "中心主题",
        n("分支主题 1", n("子主题"), n("子主题")),
        n("分支主题 2", n("子主题"), n("子主题")),
        n("分支主题 3")
    )
    return sheet("未命名导图", structure, themeId, root)
}

object Templates {

    val all: List<TemplateInfo> = listOf(
        TemplateInfo("welcome", "欢迎使用 HelloMind", "3 分钟上手全部核心操作", "入门", StructureType.MINDMAP, "aurora") {
            sheet("欢迎使用 HelloMind", StructureType.MINDMAP, "aurora",
                n(
                    "欢迎使用 HelloMind 👋",
                    n(
                        "开始使用",
                        n("双击主题即可编辑文字", markers = listOf("⭐")),
                        n("Tab：添加子主题"),
                        n("Enter：添加同级主题"),
                        n("Delete：删除所选主题"),
                        n("Ctrl + Z / Y：撤销与重做"),
                        n("拖拽空白处平移画布，滚轮缩放")
                    ),
                    n(
                        "让导图更好看",
                        n("在属性面板切换 8 种结构与 10 套主题"),
                        n("为节点添加标记、标签、备注与任务进度"),
                        n("用「概要 / 外框」突出关键分支"),
                        n("打开「大纲」视图，点击即可定位主题")
                    ),
                    n(
                        "文件与分享",
                        n("保存为 .hmm 文件，随时继续编辑"),
                        n("导出 PNG / JPEG / SVG / PDF 图片与文档"),
                        n("导入与导出 XMind、Markdown、OPML、FreeMind"),
                        n("完全离线，不上传任何数据", markers = listOf("❤️"))
                    ),
                    n(
                        "更多模板",
                        n("点击顶部「模板」选择会议纪要、项目计划、SWOT 等", markers = listOf("🎯")),
                        note = "模板会根据结构自动适配布局，可直接在此基础上修改。"
                    ),
                    note = "HelloMind 是一款 Apache-2.0 开源、完全离线的思维导图软件。\n如果你喜欢它，欢迎在 GitHub 上点一颗 Star ⭐"
                )
            )
        },
        TemplateInfo("meeting", "会议纪要", "议题、结论与待办一目了然", "工作", StructureType.LOGIC_RIGHT, "ocean") {
            sheet("会议纪要", StructureType.LOGIC_RIGHT, "ocean",
                n(
                    "产品周会 · 12 月第 4 周",
                    n("会议信息", n("时间：周一 10:00"), n("地点：3F 会议室"), n("参会人：产品 / 设计 / 研发 / 测试")),
                    n("上周回顾", n("完成登录改版上线", markers = listOf("✅")), n("修复 12 个已知缺陷", markers = listOf("✅")), n("性能优化延后一周")),
                    n("本周议题", n("新版首页信息架构", note = "重点讨论首屏模块的取舍"), n("搜索体验优化"), n("春节活动方案")),
                    n("会议结论", n("首页采用方案 B：聚焦最近文件与模板", markers = listOf("🎯")), n("活动主题定为「新年新思路」")),
                    n("行动项", n("输出新版首页原型 · 设计组 · 周三前", labels = listOf("待办"), markers = listOf("⏰")), n("完成搜索埋点 · 客户端 · 周五前", labels = listOf("待办")), n("活动预算评估 · 运营 · 下周一", labels = listOf("待办")))
                )
            )
        },
        TemplateInfo("project", "项目计划", "从需求到上线的完整拆解", "工作", StructureType.ORG_CHART, "forest") {
            sheet("项目计划", StructureType.ORG_CHART, "forest",
                n(
                    "HelloMind 1.0 项目计划",
                    n("需求与调研", n("竞品分析"), n("用户访谈"), n("需求清单评审"), n("优先级排序")),
                    n("设计", n("信息架构"), n("核心流程"), n("视觉规范"), n("可用性测试")),
                    n("研发", n("核心编辑器"), n("文件格式与兼容"), n("桌面端打包"), n("Android 适配")),
                    n("测试", n("功能用例"), n("兼容性测试"), n("性能基准"), n("回归与发布检查")),
                    n("上线与运营", n("发布说明"), n("官网与文档"), n("用户反馈收集"), n("迭代计划"))
                )
            )
        },
        TemplateInfo("reading", "读书笔记", "把一本书读薄、读透", "学习", StructureType.MINDMAP, "paper") {
            sheet("读书笔记", StructureType.MINDMAP, "paper",
                n(
                    "《书名》读书笔记",
                    n("一句话总结", note = "合上书后，你能用一句话向朋友介绍它吗？"),
                    n("核心观点", n("观点一：……"), n("观点二：……"), n("观点三：……")),
                    n("章节要点", n("第 1 章", n("要点"), n("案例")), n("第 2 章", n("要点"), n("案例")), n("第 3 章", n("要点"))),
                    n("金句摘录", n("“……”"), n("“……”"), markers = listOf("💡")),
                    n("我的行动", n("立刻可以做的一件事", markers = listOf("🚀")), n("需要长期坚持的习惯"), labels = listOf("行动"))
                )
            )
        },
        TemplateInfo("swot", "SWOT 分析", "优势、劣势、机会、威胁", "工作", StructureType.MINDMAP, "candy") {
            sheet("SWOT 分析", StructureType.MINDMAP, "candy",
                n(
                    "SWOT 分析",
                    n("S 优势 Strengths", n("核心能力"), n("资源积累"), n("差异化特点"), markers = listOf("🔥")),
                    n("W 劣势 Weaknesses", n("待补短板"), n("资源缺口"), n("风险点"), markers = listOf("⚠️")),
                    n("O 机会 Opportunities", n("市场趋势"), n("用户痛点"), n("合作机会"), markers = listOf("🚀")),
                    n("T 威胁 Threats", n("竞争格局"), n("政策与合规"), n("替代方案"), markers = listOf("❗"))
                )
            )
        },
        TemplateInfo("brainstorm", "头脑风暴", "自由发散，先数量后质量", "创意", StructureType.MINDMAP, "neon") {
            sheet("头脑风暴", StructureType.MINDMAP, "neon",
                n(
                    "如何让产品更好用？",
                    n("更快", n("快捷键全覆盖"), n("常用操作一键直达"), n("启动即编辑")),
                    n("更美", n("主题与骨架自由搭配"), n("手绘风格"), n("精致的默认排版")),
                    n("更聪明", n("模板推荐"), n("大纲与导图双向同步"), n("本地脚本自动化"), markers = listOf("💡")),
                    n("更开放", n("开放文件格式"), n("命令行工具"), n("社区主题包")),
                    n("先别急着否定任何想法 🧠", note = "发散阶段只记录、不评判；收敛阶段再投票排序。")
                )
            )
        },
        TemplateInfo("study", "学习计划", "四周掌握一项新技能", "学习", StructureType.TIMELINE, "ocean") {
            sheet("学习计划", StructureType.TIMELINE, "ocean",
                n(
                    "四周学习计划",
                    n("第 1 周 · 打基础", n("明确目标与产出"), n("通读入门资料"), n("完成第一个小练习")),
                    n("第 2 周 · 刻意练习", n("每天 45 分钟专注练习"), n("整理错题与笔记"), n("向外行复述一次")),
                    n("第 3 周 · 做小项目", n("拆解一个小需求"), n("独立完成并记录卡点"), n("找同伴评审")),
                    n("第 4 周 · 复盘输出", n("写一篇总结文章"), n("整理可复用清单"), n("制定下一步计划"), markers = listOf("🎯"))
                )
            )
        },
        TemplateInfo("travel", "旅行规划", "把行程安排得井井有条", "生活", StructureType.TIMELINE, "sunset") {
            sheet("旅行规划", StructureType.TIMELINE, "sunset",
                n(
                    "五日城市漫游",
                    n("Day 1 · 抵达", n("机场到酒店"), n("老街夜市"), n("提前买交通卡")),
                    n("Day 2 · 人文", n("博物馆"), n("古城墙"), n("本地菜馆")),
                    n("Day 3 · 自然", n("登山看日出"), n("湖边骑行"), n("温泉放松")),
                    n("Day 4 · 城市", n("美术馆"), n("城市地标"), n("伴手礼采购")),
                    n("Day 5 · 返程", n("早午餐"), n("提前 2 小时到机场"), n("整理照片与账单"))
                )
            )
        },
        TemplateInfo("okr", "季度 OKR", "目标与关键结果对齐", "工作", StructureType.LOGIC_RIGHT, "midnight") {
            sheet("季度 OKR", StructureType.LOGIC_RIGHT, "midnight",
                n(
                    "2027 Q1 OKR",
                    n("O1 · 打造口碑产品", n("KR1：月活达到 5 万"), n("KR2：应用商店评分 ≥ 4.8"), n("KR3：核心流程完成率 ≥ 80%"), markers = listOf("🎯")),
                    n("O2 · 建设开源社区", n("KR1：GitHub 星标 3000+"), n("KR2：合并 30 个社区 PR"), n("KR3：发布 2 次大版本")),
                    n("O3 · 提升团队效率", n("KR1：发布周期缩短到 2 周"), n("KR2：自动化测试覆盖率 70%"), n("KR3：线上缺陷下降 30%"))
                )
            )
        },
        TemplateInfo("weekly", "周计划", "按天拆解任务，清爽执行", "生活", StructureType.TREE_TABLE, "aurora") {
            sheet("本周计划", StructureType.TREE_TABLE, "aurora",
                n(
                    "本周计划",
                    n("周一", n("梳理本周三件大事"), n("团队周会"), n("清空收件箱")),
                    n("周二", n("深度工作 2 小时"), n("评审设计方案"), markers = listOf("🔥")),
                    n("周三", n("核心功能开发"), n("用户回访 2 位")),
                    n("周四", n("联调与自测"), n("准备评审材料")),
                    n("周五", n("发布与复盘"), n("更新周报"), n("整理下周计划"), markers = listOf("✅")),
                    n("周末", n("运动 2 次"), n("读完一本书"), n("陪伴家人"), markers = listOf("❤️"))
                )
            )
        },
        TemplateInfo("fishbone", "鱼骨图分析", "查找问题根因的经典工具", "分析", StructureType.FISHBONE, "mono") {
            sheet("问题原因分析", StructureType.FISHBONE, "mono",
                n(
                    "上线后用户反馈变慢",
                    n("人", n("新成员不熟悉流程"), n("关键岗位缺少备份")),
                    n("机", n("构建机负载过高"), n("缓存命中率下降")),
                    n("料", n("第三方素材过大"), n("测试数据不足")),
                    n("法", n("缺少发布前性能检查"), n("回滚流程不清晰")),
                    n("环", n("网络波动"), n("高峰期并发突增"))
                )
            )
        },
        TemplateInfo("stack", "产品架构拆解", "用括号图看清整体与局部", "学习", StructureType.BRACKET, "ocean") {
            sheet("产品架构拆解", StructureType.BRACKET, "ocean",
                n(
                    "HelloMind 架构",
                    n("界面层", n("画布与交互"), n("属性面板"), n("大纲视图"), n("模板中心")),
                    n("核心层", n("文档模型"), n("布局引擎"), n("渲染引擎"), n("命令与撤销")),
                    n("格式层", n("自有 .hmm 格式"), n("XMind 导入导出"), n("Markdown / OPML"), n("图片与 PDF 导出")),
                    n("平台层", n("Windows 桌面"), n("Android 手机与平板"), n("文件对话框"), n("完全离线运行"))
                )
            )
        },
        TemplateInfo("decision", "方案决策", "把选项摆上桌面再决定", "分析", StructureType.LOGIC_RIGHT, "sakura") {
            sheet("技术方案决策", StructureType.LOGIC_RIGHT, "sakura",
                n(
                    "是否自研渲染引擎？",
                    n("方案 A · 自研引擎", n("优点：可控、离线、跨端复用"), n("缺点：前期投入大"), n("风险：布局细节多"), markers = listOf("⭐")),
                    n("方案 B · 复用开源内核", n("优点：起步快、功能多"), n("缺点：上游停更风险"), n("风险：许可证与定制受限")),
                    n("方案 C · 采购商业组件", n("优点：省时间"), n("缺点：成本高、不可控"), n("风险：续费与锁定")),
                    n("评估维度", n("长期成本"), n("团队熟悉度"), n("离线与隐私"), n("可维护性")),
                    n("结论：选择方案 A，先做最小可用内核", markers = listOf("✅"))
                )
            )
        }
    )

    fun byId(id: String): TemplateInfo? = all.firstOrNull { it.id == id }

    /** Create a fresh document from a template (ensures fresh ids across repeated use). */
    fun createDocument(template: TemplateInfo): MindMapDoc {
        val s = template.build()
        return MindMapDoc(sheets = listOf(s))
    }

    /** Demo document with a couple of summary/boundary/relationship decorations, used for previews and tests. */
    fun showcase(): Sheet {
        val s = byId("welcome")!!.build()
        return s
    }
}
