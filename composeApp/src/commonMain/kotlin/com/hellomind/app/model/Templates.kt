package com.hellomind.app.model

import com.hellomind.app.i18n.L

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
        L("中心主题"),
        n(L("分支主题 1"), n(L("子主题")), n(L("子主题"))),
        n(L("分支主题 2"), n(L("子主题")), n(L("子主题"))),
        n(L("分支主题 3"))
    )
    return sheet(L("未命名导图"), structure, themeId, root)
}

object Templates {

    val all: List<TemplateInfo> get() = listOf(
        TemplateInfo("welcome", L("欢迎使用 HelloMind"), L("3 分钟上手全部核心操作"), L("入门"), StructureType.MINDMAP, "aurora") {
            sheet(L("欢迎使用 HelloMind"), StructureType.MINDMAP, "aurora",
                n(
                    L("欢迎使用 HelloMind 👋"),
                    n(
                        L("开始使用"),
                        n(L("双击主题即可编辑文字"), markers = listOf("⭐")),
                        n(L("Tab：添加子主题")),
                        n(L("Enter：添加同级主题")),
                        n(L("Delete：删除所选主题")),
                        n(L("Ctrl + Z / Y：撤销与重做")),
                        n(L("拖拽空白处平移画布，滚轮缩放"))
                    ),
                    n(
                        L("让导图更好看"),
                        n(L("在属性面板切换 8 种结构与 10 套主题")),
                        n(L("为节点添加标记、标签、备注与任务进度")),
                        n(L("用「概要 / 外框」突出关键分支")),
                        n(L("打开「大纲」视图，点击即可定位主题"))
                    ),
                    n(
                        L("文件与分享"),
                        n(L("保存为 .hmm 文件，随时继续编辑")),
                        n(L("导出 PNG / JPEG / SVG / PDF 图片与文档")),
                        n(L("导入与导出 XMind、Markdown、OPML、FreeMind")),
                        n(L("完全离线，不上传任何数据"), markers = listOf("❤️"))
                    ),
                    n(
                        L("更多模板"),
                        n(L("点击顶部「模板」选择会议纪要、项目计划、SWOT 等"), markers = listOf("🎯")),
                        note = L("模板会根据结构自动适配布局，可直接在此基础上修改。")
                    ),
                    note = L("HelloMind 是一款 Apache-2.0 开源、完全离线的思维导图软件。\n如果你喜欢它，欢迎在 GitHub 上点一颗 Star ⭐")
                )
            )
        },
        TemplateInfo("meeting", L("会议纪要"), L("议题、结论与待办一目了然"), L("工作"), StructureType.LOGIC_RIGHT, "ocean") {
            sheet(L("会议纪要"), StructureType.LOGIC_RIGHT, "ocean",
                n(
                    L("产品周会 · 12 月第 4 周"),
                    n(L("会议信息"), n(L("时间：周一 10:00")), n(L("地点：3F 会议室")), n(L("参会人：产品 / 设计 / 研发 / 测试"))),
                    n(L("上周回顾"), n(L("完成登录改版上线"), markers = listOf("✅")), n(L("修复 12 个已知缺陷"), markers = listOf("✅")), n(L("性能优化延后一周"))),
                    n(L("本周议题"), n(L("新版首页信息架构"), note = L("重点讨论首屏模块的取舍")), n(L("搜索体验优化")), n(L("春节活动方案"))),
                    n(L("会议结论"), n(L("首页采用方案 B：聚焦最近文件与模板"), markers = listOf("🎯")), n(L("活动主题定为「新年新思路」"))),
                    n(L("行动项"), n(L("输出新版首页原型 · 设计组 · 周三前"), labels = listOf(L("待办")), markers = listOf("⏰")), n(L("完成搜索埋点 · 客户端 · 周五前"), labels = listOf(L("待办"))), n(L("活动预算评估 · 运营 · 下周一"), labels = listOf(L("待办"))))
                )
            )
        },
        TemplateInfo("project", L("项目计划"), L("从需求到上线的完整拆解"), L("工作"), StructureType.ORG_CHART, "forest") {
            sheet(L("项目计划"), StructureType.ORG_CHART, "forest",
                n(
                    L("HelloMind 1.0 项目计划"),
                    n(L("需求与调研"), n(L("竞品分析")), n(L("用户访谈")), n(L("需求清单评审")), n(L("优先级排序"))),
                    n(L("设计"), n(L("信息架构")), n(L("核心流程")), n(L("视觉规范")), n(L("可用性测试"))),
                    n(L("研发"), n(L("核心编辑器")), n(L("文件格式与兼容")), n(L("桌面端打包")), n(L("Android 适配"))),
                    n(L("测试"), n(L("功能用例")), n(L("兼容性测试")), n(L("性能基准")), n(L("回归与发布检查"))),
                    n(L("上线与运营"), n(L("发布说明")), n(L("官网与文档")), n(L("用户反馈收集")), n(L("迭代计划")))
                )
            )
        },
        TemplateInfo("reading", L("读书笔记"), L("把一本书读薄、读透"), L("学习"), StructureType.MINDMAP, "paper") {
            sheet(L("读书笔记"), StructureType.MINDMAP, "paper",
                n(
                    L("《书名》读书笔记"),
                    n(L("一句话总结"), note = L("合上书后，你能用一句话向朋友介绍它吗？")),
                    n(L("核心观点"), n(L("观点一：……")), n(L("观点二：……")), n(L("观点三：……"))),
                    n(L("章节要点"), n(L("第 1 章"), n(L("要点")), n(L("案例"))), n(L("第 2 章"), n(L("要点")), n(L("案例"))), n(L("第 3 章"), n(L("要点")))),
                    n(L("金句摘录"), n("“……”"), n("“……”"), markers = listOf("💡")),
                    n(L("我的行动"), n(L("立刻可以做的一件事"), markers = listOf("🚀")), n(L("需要长期坚持的习惯")), labels = listOf(L("行动")))
                )
            )
        },
        TemplateInfo("swot", L("SWOT 分析"), L("优势、劣势、机会、威胁"), L("工作"), StructureType.MINDMAP, "candy") {
            sheet(L("SWOT 分析"), StructureType.MINDMAP, "candy",
                n(
                    L("SWOT 分析"),
                    n(L("S 优势 Strengths"), n(L("核心能力")), n(L("资源积累")), n(L("差异化特点")), markers = listOf("🔥")),
                    n(L("W 劣势 Weaknesses"), n(L("待补短板")), n(L("资源缺口")), n(L("风险点")), markers = listOf("⚠️")),
                    n(L("O 机会 Opportunities"), n(L("市场趋势")), n(L("用户痛点")), n(L("合作机会")), markers = listOf("🚀")),
                    n(L("T 威胁 Threats"), n(L("竞争格局")), n(L("政策与合规")), n(L("替代方案")), markers = listOf("❗"))
                )
            )
        },
        TemplateInfo("brainstorm", L("头脑风暴"), L("自由发散，先数量后质量"), L("创意"), StructureType.MINDMAP, "neon") {
            sheet(L("头脑风暴"), StructureType.MINDMAP, "neon",
                n(
                    L("如何让产品更好用？"),
                    n(L("更快"), n(L("快捷键全覆盖")), n(L("常用操作一键直达")), n(L("启动即编辑"))),
                    n(L("更美"), n(L("主题与骨架自由搭配")), n(L("手绘风格")), n(L("精致的默认排版"))),
                    n(L("更聪明"), n(L("模板推荐")), n(L("大纲与导图双向同步")), n(L("本地脚本自动化")), markers = listOf("💡")),
                    n(L("更开放"), n(L("开放文件格式")), n(L("命令行工具")), n(L("社区主题包"))),
                    n(L("先别急着否定任何想法 🧠"), note = L("发散阶段只记录、不评判；收敛阶段再投票排序。"))
                )
            )
        },
        TemplateInfo("study", L("学习计划"), L("四周掌握一项新技能"), L("学习"), StructureType.TIMELINE, "ocean") {
            sheet(L("学习计划"), StructureType.TIMELINE, "ocean",
                n(
                    L("四周学习计划"),
                    n(L("第 1 周 · 打基础"), n(L("明确目标与产出")), n(L("通读入门资料")), n(L("完成第一个小练习"))),
                    n(L("第 2 周 · 刻意练习"), n(L("每天 45 分钟专注练习")), n(L("整理错题与笔记")), n(L("向外行复述一次"))),
                    n(L("第 3 周 · 做小项目"), n(L("拆解一个小需求")), n(L("独立完成并记录卡点")), n(L("找同伴评审"))),
                    n(L("第 4 周 · 复盘输出"), n(L("写一篇总结文章")), n(L("整理可复用清单")), n(L("制定下一步计划")), markers = listOf("🎯"))
                )
            )
        },
        TemplateInfo("travel", L("旅行规划"), L("把行程安排得井井有条"), L("生活"), StructureType.TIMELINE, "sunset") {
            sheet(L("旅行规划"), StructureType.TIMELINE, "sunset",
                n(
                    L("五日城市漫游"),
                    n(L("Day 1 · 抵达"), n(L("机场到酒店")), n(L("老街夜市")), n(L("提前买交通卡"))),
                    n(L("Day 2 · 人文"), n(L("博物馆")), n(L("古城墙")), n(L("本地菜馆"))),
                    n(L("Day 3 · 自然"), n(L("登山看日出")), n(L("湖边骑行")), n(L("温泉放松"))),
                    n(L("Day 4 · 城市"), n(L("美术馆")), n(L("城市地标")), n(L("伴手礼采购"))),
                    n(L("Day 5 · 返程"), n(L("早午餐")), n(L("提前 2 小时到机场")), n(L("整理照片与账单")))
                )
            )
        },
        TemplateInfo("okr", L("季度 OKR"), L("目标与关键结果对齐"), L("工作"), StructureType.LOGIC_RIGHT, "midnight") {
            sheet(L("季度 OKR"), StructureType.LOGIC_RIGHT, "midnight",
                n(
                    "2027 Q1 OKR",
                    n(L("O1 · 打造口碑产品"), n(L("KR1：月活达到 5 万")), n(L("KR2：应用商店评分 ≥ 4.8")), n(L("KR3：核心流程完成率 ≥ 80%")), markers = listOf("🎯")),
                    n(L("O2 · 建设开源社区"), n(L("KR1：GitHub 星标 3000+")), n(L("KR2：合并 30 个社区 PR")), n(L("KR3：发布 2 次大版本"))),
                    n(L("O3 · 提升团队效率"), n(L("KR1：发布周期缩短到 2 周")), n(L("KR2：自动化测试覆盖率 70%")), n(L("KR3：线上缺陷下降 30%")))
                )
            )
        },
        TemplateInfo("weekly", L("周计划"), L("按天拆解任务，清爽执行"), L("生活"), StructureType.TREE_TABLE, "aurora") {
            sheet(L("本周计划"), StructureType.TREE_TABLE, "aurora",
                n(
                    L("本周计划"),
                    n(L("周一"), n(L("梳理本周三件大事")), n(L("团队周会")), n(L("清空收件箱"))),
                    n(L("周二"), n(L("深度工作 2 小时")), n(L("评审设计方案")), markers = listOf("🔥")),
                    n(L("周三"), n(L("核心功能开发")), n(L("用户回访 2 位"))),
                    n(L("周四"), n(L("联调与自测")), n(L("准备评审材料"))),
                    n(L("周五"), n(L("发布与复盘")), n(L("更新周报")), n(L("整理下周计划")), markers = listOf("✅")),
                    n(L("周末"), n(L("运动 2 次")), n(L("读完一本书")), n(L("陪伴家人")), markers = listOf("❤️"))
                )
            )
        },
        TemplateInfo("fishbone", L("鱼骨图分析"), L("查找问题根因的经典工具"), L("分析"), StructureType.FISHBONE, "mono") {
            sheet(L("问题原因分析"), StructureType.FISHBONE, "mono",
                n(
                    L("上线后用户反馈变慢"),
                    n(L("人"), n(L("新成员不熟悉流程")), n(L("关键岗位缺少备份"))),
                    n(L("机"), n(L("构建机负载过高")), n(L("缓存命中率下降"))),
                    n(L("料"), n(L("第三方素材过大")), n(L("测试数据不足"))),
                    n(L("法"), n(L("缺少发布前性能检查")), n(L("回滚流程不清晰"))),
                    n(L("环"), n(L("网络波动")), n(L("高峰期并发突增")))
                )
            )
        },
        TemplateInfo("stack", L("产品架构拆解"), L("用括号图看清整体与局部"), L("学习"), StructureType.BRACKET, "ocean") {
            sheet(L("产品架构拆解"), StructureType.BRACKET, "ocean",
                n(
                    L("HelloMind 架构"),
                    n(L("界面层"), n(L("画布与交互")), n(L("属性面板")), n(L("大纲视图")), n(L("模板中心"))),
                    n(L("核心层"), n(L("文档模型")), n(L("布局引擎")), n(L("渲染引擎")), n(L("命令与撤销"))),
                    n(L("格式层"), n(L("自有 .hmm 格式")), n(L("XMind 导入导出")), n("Markdown / OPML"), n(L("图片与 PDF 导出"))),
                    n(L("平台层"), n(L("Windows 桌面")), n(L("Android 手机与平板")), n(L("文件对话框")), n(L("完全离线运行")))
                )
            )
        },
        TemplateInfo("decision", L("方案决策"), L("把选项摆上桌面再决定"), L("分析"), StructureType.LOGIC_RIGHT, "sakura") {
            sheet(L("技术方案决策"), StructureType.LOGIC_RIGHT, "sakura",
                n(
                    L("是否自研渲染引擎？"),
                    n(L("方案 A · 自研引擎"), n(L("优点：可控、离线、跨端复用")), n(L("缺点：前期投入大")), n(L("风险：布局细节多")), markers = listOf("⭐")),
                    n(L("方案 B · 复用开源内核"), n(L("优点：起步快、功能多")), n(L("缺点：上游停更风险")), n(L("风险：许可证与定制受限"))),
                    n(L("方案 C · 采购商业组件"), n(L("优点：省时间")), n(L("缺点：成本高、不可控")), n(L("风险：续费与锁定"))),
                    n(L("评估维度"), n(L("长期成本")), n(L("团队熟悉度")), n(L("离线与隐私")), n(L("可维护性"))),
                    n(L("结论：选择方案 A，先做最小可用内核"), markers = listOf("✅"))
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