package com.hellomind.app.model

import com.hellomind.app.i18n.L

enum class TemplateVariant(val labelKey: String) {
    EXAMPLE("示例模板"),
    BLANK("空白模板")
}

/**
 * Metadata kept alongside every bundled template. [nameKey] / [descKey] / [categoryKey] are the
 * Simplified Chinese source strings and are localized lazily by [name] / [desc] / [category], so
 * switching the UI language never leaves stale text in an already collected list.
 */
data class TemplateInfo(
    val id: String,
    val nameKey: String,
    val descKey: String,
    val categoryKey: String,
    val structure: StructureType,
    val themeId: String,
    val variant: TemplateVariant = TemplateVariant.EXAMPLE,
    /** Raw searchable keywords (mostly Chinese synonyms) that are not shown in the UI. */
    val keywords: List<String> = emptyList(),
    val build: () -> Sheet
) {
    val name: String get() = L(nameKey)
    val desc: String get() = L(descKey)
    val category: String get() = L(categoryKey)
}

private fun n(
    title: String,
    vararg children: Topic,
    note: String = "",
    markers: List<String> = emptyList(),
    labels: List<String> = emptyList(),
    link: String = ""
): Topic = topic(title = title, note = note, labels = labels, markers = markers, hyperlink = link, children = children.toList())

/** Compact branch helper for the scenario templates: one localized title + plain child leaves. */
private fun b(
    key: String,
    vararg childKeys: String,
    markers: List<String> = emptyList()
): Topic = n(
    L(key),
    *childKeys.map { n(L(it)) }.toTypedArray(),
    markers = markers
)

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

private fun template(
    id: String,
    titleKey: String,
    descKey: String,
    categoryKey: String,
    structure: StructureType,
    themeId: String,
    keywords: List<String> = emptyList(),
    variant: TemplateVariant = TemplateVariant.EXAMPLE,
    build: () -> Sheet
): TemplateInfo = TemplateInfo(
    id = id, nameKey = titleKey, descKey = descKey, categoryKey = categoryKey,
    structure = structure, themeId = themeId, variant = variant,
    keywords = keywords, build = build
)

/** Ordered category rail used by the template center. */
val TEMPLATE_CATEGORIES: List<String> = listOf("入门", "学习", "工作", "分析", "生活", "创意", "知识管理", "结构")

object Templates {

    /** 55 bundled templates: 47 example/guide scenarios + 8 blank structure starters. */
    val all: List<TemplateInfo> = listOf(
        // ------------------------------------------------------------------ 入门 / 现有场景模板
        template(
            "welcome", "欢迎使用 HelloMind", "3 分钟上手全部核心操作", "入门",
            StructureType.MINDMAP, "aurora", listOf("教程", "帮助", "快捷键", "上手")
        ) {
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
                        n(L("在属性面板切换 8 种结构与 {0} 套主题", Themes.all.size)),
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
                        n(L("点击顶部「模板」按分类、标签和搜索挑选模板"), markers = listOf("🎯")),
                        n(L("空白模板适合从头开始，示例模板可照着修改")),
                        note = L("模板会根据结构自动适配布局，可直接在此基础上修改。")
                    ),
                    note = L("HelloMind 是一款 Apache-2.0 开源、完全离线的思维导图软件。\n如果你喜欢它，欢迎在 GitHub 上点一颗 Star ⭐")
                )
            )
        },
        template(
            "meeting", "会议纪要", "议题、结论与待办一目了然", "工作",
            StructureType.LOGIC_RIGHT, "ocean", listOf("会议", "纪要", "行动项", "周会")
        ) {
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
        template(
            "project", "项目计划", "从需求到上线的完整拆解", "工作",
            StructureType.ORG_CHART, "forest", listOf("项目", "排期", "里程碑", "上线")
        ) {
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
        template(
            "reading", "读书笔记", "把一本书读薄、读透", "学习",
            StructureType.MINDMAP, "paper", listOf("读书", "笔记", "摘录", "书评")
        ) {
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
        template(
            "swot", "SWOT 分析", "优势、劣势、机会、威胁", "分析",
            StructureType.MINDMAP, "candy", listOf("SWOT", "战略", "竞争", "分析")
        ) {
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
        template(
            "brainstorm", "头脑风暴", "自由发散，先数量后质量", "创意",
            StructureType.MINDMAP, "neon", listOf("创意", "发散", "灵感", "点子")
        ) {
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
        template(
            "study", "学习计划", "四周掌握一项新技能", "学习",
            StructureType.TIMELINE, "ocean", listOf("学习", "四周", "技能", "计划")
        ) {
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
        template(
            "travel", "旅行规划", "把行程安排得井井有条", "生活",
            StructureType.TIMELINE, "sunset", listOf("旅行", "行程", "出游", "攻略")
        ) {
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
        template(
            "okr", "季度 OKR", "目标与关键结果对齐", "工作",
            StructureType.LOGIC_RIGHT, "midnight", listOf("OKR", "目标", "关键结果", "季度")
        ) {
            sheet(L("季度 OKR"), StructureType.LOGIC_RIGHT, "midnight",
                n(
                    "2027 Q1 OKR",
                    n(L("O1 · 打造口碑产品"), n(L("KR1：月活达到 5 万")), n(L("KR2：应用商店评分 ≥ 4.8")), n(L("KR3：核心流程完成率 ≥ 80%")), markers = listOf("🎯")),
                    n(L("O2 · 建设开源社区"), n(L("KR1：GitHub 星标 3000+")), n(L("KR2：合并 30 个社区 PR")), n(L("KR3：发布 2 次大版本"))),
                    n(L("O3 · 提升团队效率"), n(L("KR1：发布周期缩短到 2 周")), n(L("KR2：自动化测试覆盖率 70%")), n(L("KR3：线上缺陷下降 30%")))
                )
            )
        },
        template(
            "weekly", "周计划", "按天拆解任务，清爽执行", "生活",
            StructureType.TREE_TABLE, "aurora", listOf("周计划", "日程", "待办", "一周")
        ) {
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
        template(
            "fishbone", "鱼骨图分析", "查找问题根因的经典工具", "分析",
            StructureType.FISHBONE, "mono", listOf("鱼骨图", "根因", "因果", "问题分析")
        ) {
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
        template(
            "stack", "产品架构拆解", "用括号图看清整体与局部", "学习",
            StructureType.BRACKET, "ocean", listOf("架构", "括号图", "拆解", "系统")
        ) {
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
        template(
            "decision", "方案决策", "把选项摆上桌面再决定", "分析",
            StructureType.LOGIC_RIGHT, "sakura", listOf("决策", "方案", "对比", "选型")
        ) {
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
        },

        // ------------------------------------------------------------------ 学习（新增 5）
        template(
            "cornell", "康奈尔笔记", "分区记录、提炼与复习", "学习",
            StructureType.TREE_TABLE, "library", listOf("康奈尔", "课堂", "笔记", "复习")
        ) {
            sheet(L("康奈尔笔记"), StructureType.TREE_TABLE, "library",
                n(
                    L("康奈尔笔记"),
                    b("重点内容", "待补充", "待补充"),
                    b("疑问", "待补充", "待补充"),
                    b("结论", "待补充"),
                    b("复习安排", "下一步")
                )
            )
        },
        template(
            "course", "课程笔记", "按章节梳理课堂重点", "学习",
            StructureType.LOGIC_RIGHT, "solstice", listOf("课程", "课堂", "笔记", "章节")
        ) {
            sheet(L("课程笔记"), StructureType.LOGIC_RIGHT, "solstice",
                n(
                    L("课程笔记"),
                    b("章节", "重点内容", "疑问"),
                    b("关键发现", "待补充"),
                    b("练习任务", "待补充"),
                    b("复习安排", "下一步")
                )
            )
        },
        template(
            "exam", "考试复习计划", "倒排复习进度与自测", "学习",
            StructureType.TIMELINE, "dawn", listOf("考试", "复习", "备考", "计划")
        ) {
            sheet(L("考试复习计划"), StructureType.TIMELINE, "dawn",
                n(
                    L("考试复习计划"),
                    b("目标", "待补充"),
                    b("阶段", "重点内容", "复习安排"),
                    b("自测问题", "待补充"),
                    b("注意事项", "待补充")
                )
            )
        },
        template(
            "mistakes", "错题分析", "定位错因，避免重复犯错", "学习",
            StructureType.LOGIC_RIGHT, "sakura", listOf("错题", "错因", "订正", "学习")
        ) {
            sheet(L("错题分析"), StructureType.LOGIC_RIGHT, "sakura",
                n(
                    L("错题分析"),
                    b("问题", "待补充"),
                    b("错因", "待补充"),
                    b("正确思路", "待补充"),
                    b("复习安排", "下一步")
                )
            )
        },
        template(
            "thesis", "论文提纲", "从选题到结论的写作骨架", "学习",
            StructureType.TREE_TABLE, "paper", listOf("论文", "提纲", "写作", "研究")
        ) {
            sheet(L("论文提纲"), StructureType.TREE_TABLE, "paper",
                n(
                    L("论文提纲"),
                    b("背景", "待补充"),
                    b("目标", "待补充"),
                    b("章节", "重点内容", "关键发现"),
                    b("结论", "待补充"),
                    b("参考资料", "待补充")
                )
            )
        },

        // ------------------------------------------------------------------ 工作（新增 7）
        template(
            "weekly_report", "周报与月报", "汇报进展、问题与下周计划", "工作",
            StructureType.LOGIC_RIGHT, "ocean", listOf("周报", "月报", "汇报", "总结")
        ) {
            sheet(L("周报与月报"), StructureType.LOGIC_RIGHT, "ocean",
                n(
                    L("周报与月报"),
                    b("本周重点", "关键成果"),
                    b("问题", "行动项"),
                    b("下阶段计划", "待补充"),
                    b("负责人", "截止时间")
                )
            )
        },
        template(
            "retro", "项目复盘", "回顾目标、结果与经验教训", "工作",
            StructureType.MINDMAP, "mint", listOf("复盘", "总结", "项目", "经验")
        ) {
            sheet(L("项目复盘"), StructureType.MINDMAP, "mint",
                n(
                    L("项目复盘"),
                    b("目标", "关键成果"),
                    b("做得好的", "关键发现"),
                    b("待改进", "原因"),
                    b("经验沉淀", "下一步")
                )
            )
        },
        template(
            "requirements", "需求评审", "澄清背景、范围与验收标准", "工作",
            StructureType.LOGIC_RIGHT, "mist", listOf("需求", "评审", "范围", "验收")
        ) {
            sheet(L("需求评审"), StructureType.LOGIC_RIGHT, "mist",
                n(
                    L("需求评审"),
                    b("背景", "目标", "现状"),
                    b("范围", "待补充"),
                    b("目标用户", "待补充"),
                    b("验收标准", "评估标准"),
                    b("风险与应对", "下一步")
                )
            )
        },
        template(
            "release_checklist", "发布检查单", "上线前逐项确认，降低风险", "工作",
            StructureType.ORG_CHART, "graphite", listOf("发布", "上线", "检查单", "回滚")
        ) {
            sheet(L("发布检查单"), StructureType.ORG_CHART, "graphite",
                n(
                    L("发布检查单"),
                    b("检查项", "负责人"),
                    b("验收标准", "待补充"),
                    b("截止时间", "待补充"),
                    b("回滚方案", "待补充"),
                    b("风险与应对", "下一步")
                )
            )
        },
        template(
            "self_review", "述职报告", "讲清成果、价值与成长", "工作",
            StructureType.LOGIC_RIGHT, "violet", listOf("述职", "汇报", "成果", "成长")
        ) {
            sheet(L("述职报告"), StructureType.LOGIC_RIGHT, "violet",
                n(
                    L("述职报告"),
                    b("关键成果", "项目成果"),
                    b("核心价值", "待补充"),
                    b("不足与反思", "待改进"),
                    b("收获", "下一步")
                )
            )
        },
        template(
            "interview", "招聘面试", "结构化评估候选人", "工作",
            StructureType.TREE_TABLE, "mocha", listOf("招聘", "面试", "候选人", "评估")
        ) {
            sheet(L("招聘面试"), StructureType.TREE_TABLE, "mocha",
                n(
                    L("招聘面试"),
                    b("岗位职责", "待补充"),
                    b("项目成果", "待补充"),
                    b("专业能力", "待补充"),
                    b("综合评估", "待补充"),
                    b("注意事项", "待补充")
                )
            )
        },
        template(
            "handover", "工作交接", "事项、资料与进度一键交接", "工作",
            StructureType.LOGIC_RIGHT, "library", listOf("交接", "离职", "事项", "资料")
        ) {
            sheet(L("工作交接"), StructureType.LOGIC_RIGHT, "library",
                n(
                    L("工作交接"),
                    b("在办事项", "当前进展", "下一步"),
                    b("资料与权限", "待补充"),
                    b("联系人", "待补充"),
                    b("截止时间", "注意事项")
                )
            )
        },

        // ------------------------------------------------------------------ 分析（新增 5）
        template(
            "5w2h", "5W2H 分析", "七个维度把问题问清楚", "分析",
            StructureType.LOGIC_RIGHT, "solstice", listOf("5W2H", "问题", "分析", "提问")
        ) {
            sheet(L("5W2H 分析"), StructureType.LOGIC_RIGHT, "solstice",
                n(
                    L("5W2H 分析"),
                    b("问题", "原因"),
                    b("目标", "待补充"),
                    b("目标用户", "待补充"),
                    b("现状", "待补充"),
                    b("行动项", "负责人", "截止时间"),
                    b("资源", "风险与应对")
                )
            )
        },
        template(
            "six_hats", "六顶思考帽", "从六个视角全面审视问题", "分析",
            StructureType.MINDMAP, "violet", listOf("六顶思考帽", "思考", "分析", "决策")
        ) {
            sheet(L("六顶思考帽"), StructureType.MINDMAP, "violet",
                n(
                    L("六顶思考帽"),
                    b("关键发现", "待补充"),
                    b("优势", "待补充"),
                    b("不足", "原因"),
                    b("目标", "机会"),
                    b("解决方案", "行动项"),
                    b("结论", "下一步")
                )
            )
        },
        template(
            "five_forces", "波特五力", "看清行业竞争格局", "分析",
            StructureType.LOGIC_LEFT, "midnight", listOf("波特五力", "竞争", "行业", "战略")
        ) {
            sheet(L("波特五力"), StructureType.LOGIC_LEFT, "midnight",
                n(
                    L("波特五力"),
                    b("竞争格局", "关键发现"),
                    b("目标用户", "待补充"),
                    b("资源", "待补充"),
                    b("机会", "待补充"),
                    b("风险与应对", "行动项")
                )
            )
        },
        template(
            "risk_matrix", "风险矩阵", "按概率与影响排定应对优先级", "分析",
            StructureType.TREE_TABLE, "coral", listOf("风险", "矩阵", "评估", "优先级")
        ) {
            sheet(L("风险矩阵"), StructureType.TREE_TABLE, "coral",
                n(
                    L("风险矩阵"),
                    b("概率与影响", "待补充"),
                    b("应对策略", "待补充"),
                    b("负责人", "待补充"),
                    b("风险与应对", "下一步")
                )
            )
        },
        template(
            "user_journey", "用户旅程", "还原用户全流程的触点与情绪", "分析",
            StructureType.TIMELINE, "dawn", listOf("用户旅程", "体验", "触点", "情绪")
        ) {
            sheet(L("用户旅程"), StructureType.TIMELINE, "dawn",
                n(
                    L("用户旅程"),
                    b("目标用户", "待补充"),
                    b("阶段", "触点与情绪"),
                    b("问题", "原因"),
                    b("解决方案", "行动项"),
                    b("机会", "下一步")
                )
            )
        },

        // ------------------------------------------------------------------ 生活（新增 6）
        template(
            "monthly", "月度计划", "本月目标、重点与节奏", "生活",
            StructureType.TIMELINE, "aurora", listOf("月度", "计划", "目标", "日程")
        ) {
            sheet(L("月度计划"), StructureType.TIMELINE, "aurora",
                n(
                    L("月度计划"),
                    b("目标", "阶段"),
                    b("本周重点", "行动项"),
                    b("资源", "待补充"),
                    b("注意事项", "下一步")
                )
            )
        },
        template(
            "moving", "搬家清单", "打包、地址与入住事项不遗漏", "生活",
            StructureType.TREE_TABLE, "mint", listOf("搬家", "清单", "入住", "打包")
        ) {
            sheet(L("搬家清单"), StructureType.TREE_TABLE, "mint",
                n(
                    L("搬家清单"),
                    b("分类", "待补充"),
                    b("预算", "待补充"),
                    b("行动项", "负责人", "截止时间"),
                    b("注意事项", "下一步")
                )
            )
        },
        template(
            "shopping", "购物清单", "按类别列清必买与预算", "生活",
            StructureType.TREE_TABLE, "lemon", listOf("购物", "清单", "采购", "预算")
        ) {
            sheet(L("购物清单"), StructureType.TREE_TABLE, "lemon",
                n(
                    L("购物清单"),
                    b("分类", "待补充"),
                    b("预算", "待补充"),
                    b("待补充", "备注"),
                    b("行动项", "下一步")
                )
            )
        },
        template(
            "fitness", "健身计划", "每周训练与饮食安排", "生活",
            StructureType.TREE_TABLE, "moss", listOf("健身", "训练", "饮食", "运动")
        ) {
            sheet(L("健身计划"), StructureType.TREE_TABLE, "moss",
                n(
                    L("健身计划"),
                    b("目标", "待补充"),
                    b("训练安排", "待补充"),
                    b("饮食建议", "待补充"),
                    b("打卡记录", "下一步")
                )
            )
        },
        template(
            "habit", "习惯打卡", "用可视化追踪养成好习惯", "生活",
            StructureType.TIMELINE, "sakura", listOf("习惯", "打卡", "坚持", "自律")
        ) {
            sheet(L("习惯打卡"), StructureType.TIMELINE, "sakura",
                n(
                    L("习惯打卡"),
                    b("目标", "关键成果"),
                    b("行动项", "截止时间"),
                    b("打卡记录", "待补充"),
                    b("收获", "下一步")
                )
            )
        },
        template(
            "recipe", "菜谱", "食材、步骤与火候一图掌握", "生活",
            StructureType.LOGIC_RIGHT, "coral", listOf("菜谱", "做饭", "食材", "步骤")
        ) {
            sheet(L("菜谱"), StructureType.LOGIC_RIGHT, "coral",
                n(
                    L("菜谱"),
                    b("分类", "待补充"),
                    b("步骤", "待补充"),
                    b("注意事项", "待补充"),
                    b("示例", "待补充")
                )
            )
        },

        // ------------------------------------------------------------------ 创意（新增 5）
        template(
            "story", "故事大纲", "起承转合与关键冲突", "创意",
            StructureType.LOGIC_RIGHT, "library", listOf("故事", "大纲", "写作", "小说")
        ) {
            sheet(L("故事大纲"), StructureType.LOGIC_RIGHT, "library",
                n(
                    L("故事大纲"),
                    b("故事背景", "待补充"),
                    b("人物关系", "待补充"),
                    b("关键冲突", "待补充"),
                    b("结论", "待补充")
                )
            )
        },
        template(
            "character", "人物设定", "性格、动机、关系与成长", "创意",
            StructureType.MINDMAP, "violet", listOf("人物", "角色", "设定", "写作")
        ) {
            sheet(L("人物设定"), StructureType.MINDMAP, "violet",
                n(
                    L("人物设定"),
                    b("性格与动机", "待补充"),
                    b("人物关系", "待补充"),
                    b("成长线", "关键冲突"),
                    b("故事背景", "待补充")
                )
            )
        },
        template(
            "world", "世界观设定", "规则、地理、势力与历史", "创意",
            StructureType.MINDMAP, "galaxy", listOf("世界观", "设定", "幻想", "写作")
        ) {
            sheet(L("世界观设定"), StructureType.MINDMAP, "galaxy",
                n(
                    L("世界观设定"),
                    b("世界规则", "待补充"),
                    b("人物关系", "待补充"),
                    b("关键冲突", "待补充"),
                    b("故事背景", "待补充"),
                    b("注意事项", "待补充")
                )
            )
        },
        template(
            "product_idea", "产品创意", "从痛点到差异化方案", "创意",
            StructureType.LOGIC_RIGHT, "neon", listOf("产品", "创意", "痛点", "方案")
        ) {
            sheet(L("产品创意"), StructureType.LOGIC_RIGHT, "neon",
                n(
                    L("产品创意"),
                    b("目标用户", "待补充"),
                    b("问题", "原因"),
                    b("解决方案", "待补充"),
                    b("核心价值", "特色与差异"),
                    b("风险与应对", "下一步")
                )
            )
        },
        template(
            "event", "活动策划", "主题、流程、物料与预算", "创意",
            StructureType.ORG_CHART, "sunset", listOf("活动", "策划", "流程", "预算")
        ) {
            sheet(L("活动策划"), StructureType.ORG_CHART, "sunset",
                n(
                    L("活动策划"),
                    b("目标", "核心价值"),
                    b("流程", "行动项"),
                    b("预算", "待补充"),
                    b("负责人", "截止时间"),
                    b("风险与应对", "下一步")
                )
            )
        },

        // ------------------------------------------------------------------ 知识管理（新增 6）
        template(
            "knowledge_base", "个人知识库", "收纳主题、资料与灵感", "知识管理",
            StructureType.TREE_TABLE, "mist", listOf("知识库", "知识管理", "资料", "第二大脑")
        ) {
            sheet(L("个人知识库"), StructureType.TREE_TABLE, "mist",
                n(
                    L("个人知识库"),
                    b("分类", "待补充"),
                    b("重点内容", "待补充"),
                    b("使用场景", "待补充"),
                    b("参考资料", "下一步")
                )
            )
        },
        template(
            "topic_reading", "主题阅读", "跨书籍对比与综合", "知识管理",
            StructureType.LOGIC_RIGHT, "paper", listOf("主题阅读", "读书", "对比", "知识管理")
        ) {
            sheet(L("主题阅读"), StructureType.LOGIC_RIGHT, "paper",
                n(
                    L("主题阅读"),
                    b("背景", "目标"),
                    b("核心观点", "关键发现"),
                    b("收获", "待补充"),
                    b("参考资料", "下一步")
                )
            )
        },
        template(
            "glossary", "术语卡", "概念、定义与例子一卡掌握", "知识管理",
            StructureType.LOGIC_RIGHT, "retro", listOf("术语", "概念", "定义", "卡片")
        ) {
            sheet(L("术语卡"), StructureType.LOGIC_RIGHT, "retro",
                n(
                    L("术语卡"),
                    b("定义", "待补充"),
                    b("使用场景", "待补充"),
                    b("相关概念", "待补充"),
                    b("参考资料", "下一步")
                )
            )
        },
        template(
            "learning_path", "学习路径", "从入门到进阶的路线图", "知识管理",
            StructureType.TIMELINE, "solstice", listOf("学习路径", "路线图", "技能", "进阶")
        ) {
            sheet(L("学习路径"), StructureType.TIMELINE, "solstice",
                n(
                    L("学习路径"),
                    b("阶段", "阶段目标", "待补充"),
                    b("学习资源", "待补充"),
                    b("练习任务", "待补充"),
                    b("自测问题", "下一步")
                )
            )
        },
        template(
            "problem_solving", "问题解决", "定义、分析、方案与验证", "知识管理",
            StructureType.LOGIC_RIGHT, "mint", listOf("问题解决", "分析", "方案", "验证")
        ) {
            sheet(L("问题解决"), StructureType.LOGIC_RIGHT, "mint",
                n(
                    L("问题解决"),
                    b("问题", "现状"),
                    b("原因", "关键发现"),
                    b("解决方案", "行动项"),
                    b("验收标准", "下一步")
                )
            )
        },
        template(
            "decision_log", "决策记录", "记录背景、选项与理由", "知识管理",
            StructureType.TREE_TABLE, "mocha", listOf("决策", "记录", "理由", "复盘")
        ) {
            sheet(L("决策记录"), StructureType.TREE_TABLE, "mocha",
                n(
                    L("决策记录"),
                    b("背景", "目标"),
                    b("备选方案", "待补充"),
                    b("决定与理由", "待补充"),
                    b("风险与应对", "下一步")
                )
            )
        },

        // ------------------------------------------------------------------ 8 套结构入门（空白模板）
        template(
            "starter_mindmap", "思维导图 · 结构入门", "最经典的中心发散结构", "结构",
            StructureType.MINDMAP, "aurora", listOf("结构", "思维导图", "空白"), variant = TemplateVariant.BLANK
        ) { starterSheet("思维导图", StructureType.MINDMAP, "aurora") },
        template(
            "starter_logic_right", "逻辑图（右）· 结构入门", "从左到右的层级展开", "结构",
            StructureType.LOGIC_RIGHT, "ocean", listOf("结构", "逻辑图", "空白"), variant = TemplateVariant.BLANK
        ) { starterSheet("逻辑图（右）", StructureType.LOGIC_RIGHT, "ocean") },
        template(
            "starter_logic_left", "逻辑图（左）· 结构入门", "从右到左的层级展开", "结构",
            StructureType.LOGIC_LEFT, "solstice", listOf("结构", "逻辑图", "空白"), variant = TemplateVariant.BLANK
        ) { starterSheet("逻辑图（左）", StructureType.LOGIC_LEFT, "solstice") },
        template(
            "starter_org", "组织架构图 · 结构入门", "自上而下的汇报关系", "结构",
            StructureType.ORG_CHART, "forest", listOf("结构", "组织架构", "空白"), variant = TemplateVariant.BLANK
        ) { starterSheet("组织架构图", StructureType.ORG_CHART, "forest") },
        template(
            "starter_tree_table", "树型表格 · 结构入门", "像表格一样对比层级内容", "结构",
            StructureType.TREE_TABLE, "mist", listOf("结构", "树型表格", "空白"), variant = TemplateVariant.BLANK
        ) { starterSheet("树型表格", StructureType.TREE_TABLE, "mist") },
        template(
            "starter_timeline", "时间轴 · 结构入门", "按时间顺序推进事项", "结构",
            StructureType.TIMELINE, "dawn", listOf("结构", "时间轴", "空白"), variant = TemplateVariant.BLANK
        ) { starterSheet("时间轴", StructureType.TIMELINE, "dawn") },
        template(
            "starter_fishbone", "鱼骨图 · 结构入门", "从人机料法环找原因", "结构",
            StructureType.FISHBONE, "graphite", listOf("结构", "鱼骨图", "空白"), variant = TemplateVariant.BLANK
        ) { starterSheet("鱼骨图", StructureType.FISHBONE, "graphite") },
        template(
            "starter_bracket", "括号图 · 结构入门", "整体与局部的拆解", "结构",
            StructureType.BRACKET, "library", listOf("结构", "括号图", "空白"), variant = TemplateVariant.BLANK
        ) { starterSheet("括号图", StructureType.BRACKET, "library") }
    )

    /** Generic, localized starter skeleton used by the eight structure templates. */
    private fun starterSheet(name: String, structure: StructureType, themeId: String): Sheet {
        val root = n(
            L(name),
            n(L("分支主题 1"), n(L("子主题")), n(L("子主题"))),
            n(L("分支主题 2"), n(L("子主题")), n(L("子主题"))),
            n(L("分支主题 3"), n(L("子主题"))),
            note = L("双击主题即可编辑文字")
        )
        return sheet(L(name), structure, themeId, root)
    }

    fun byId(id: String): TemplateInfo? = all.firstOrNull { it.id == id }

    /** Six curated cards shown on the home screen; the full catalog opens in TemplatePickerDialog. */
    val featured: List<TemplateInfo> = listOf("welcome", "meeting", "reading", "swot", "weekly_report", "product_idea")
        .mapNotNull { byId(it) }

    /** Create a fresh document from a template (ensures fresh ids across repeated use). */
    fun createDocument(template: TemplateInfo): MindMapDoc {
        val s = template.build()
        return MindMapDoc(sheets = listOf(s))
    }

    /** Demo document shown in the home hero preview; built from the localized welcome template. */
    fun showcase(): Sheet = byId("welcome")!!.build()
}
