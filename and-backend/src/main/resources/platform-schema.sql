CREATE TABLE IF NOT EXISTS platform_users (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 username VARCHAR(80) NOT NULL UNIQUE,
 password_hash VARCHAR(150) NOT NULL,
 role VARCHAR(12) NOT NULL
);
CREATE TABLE IF NOT EXISTS platform_sessions (
 token CHAR(36) PRIMARY KEY,
 user_id BIGINT NOT NULL,
 expires_at TIMESTAMP NOT NULL
);
CREATE TABLE IF NOT EXISTS platform_enrollments (
 user_id BIGINT NOT NULL,
 course_id BIGINT NOT NULL,
 `mode` VARCHAR(16) NOT NULL,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 PRIMARY KEY (user_id, course_id)
);
CREATE TABLE IF NOT EXISTS platform_materials (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 course_id BIGINT NOT NULL,
 title VARCHAR(200) NOT NULL,
 file_key CHAR(36) NOT NULL UNIQUE
);
CREATE TABLE IF NOT EXISTS platform_progress (
 user_id BIGINT NOT NULL,
 course_id BIGINT NOT NULL,
 lesson_id BIGINT NOT NULL,
 watched_sec INT NOT NULL,
 is_completed TINYINT NOT NULL,
 PRIMARY KEY (user_id, course_id, lesson_id)
);
CREATE TABLE IF NOT EXISTS platform_discussion (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 course_id BIGINT NOT NULL,
 module_id INT NOT NULL,
 author_id BIGINT NOT NULL,
 parent_id BIGINT,
 body VARCHAR(2000) NOT NULL,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 INDEX platform_discussion_module (course_id, module_id, id)
);
INSERT INTO courses (title, category, description, price, is_published)
SELECT * FROM (
    -- 1. 移动开发（5门）
    SELECT 'Kotlin 与 Compose 实战', '移动开发', '从零构建现代化声明式 Android 界面与状态管理', 0.00, 1 UNION ALL
    SELECT 'Jetpack 架构组件进阶', '移动开发', '深入掌握 ViewModel、StateFlow、Room 与导航设计', 29.00, 1 UNION ALL
    SELECT 'Android 性能优化与内存治理', '移动开发', '排查卡顿、内存泄漏与启动耗时，提升复杂页面流畅度', 39.00, 1 UNION ALL
    SELECT 'Media3 音视频与流媒体开发', '移动开发', '实现本地/网络视频播放、进度同步与自定义播放控制', 19.00, 1 UNION ALL
    SELECT '跨端开发与小程序实战', '移动开发', '打通多端组件规范与工程化发布流程', 29.00, 1 UNION ALL

    -- 2. 人工智能（5门）
    SELECT '机器学习核心算法与实践', '人工智能', '系统理解监督学习、正则化、树模型与特征工程', 39.00, 1 UNION ALL
    SELECT 'PyTorch 深度学习入门', '人工智能', '掌握张量计算、自动求导、训练循环与模型保存', 29.00, 1 UNION ALL
    SELECT '计算机视觉与图像分割', '人工智能', '学习卷积网络、目标检测与像素级语义分割方法', 49.00, 1 UNION ALL
    SELECT '图神经网络基础与应用', '人工智能', '理解图结构表示学习、消息传递与典型图任务', 49.00, 1 UNION ALL
    SELECT '强化学习与决策控制', '人工智能', '掌握马尔可夫决策过程、价值迭代与策略梯度方法', 39.00, 1 UNION ALL

    -- 3. 后端架构（5门）
    SELECT 'Spring Boot 服务端开发实战', '后端架构', '快速搭建高可用 RESTful 接口、参数校验与统一异常处理', 0.00, 1 UNION ALL
    SELECT 'MySQL 索引调优与事务机制', '后端架构', '剖析 B+ 树索引、执行计划、锁机制与隔离级别', 39.00, 1 UNION ALL
    SELECT 'Redis 缓存架构与高并发设计', '后端架构', '解决缓存穿透、雪崩、分布式锁与热点 Key 问题', 29.00, 1 UNION ALL
    SELECT '文件存储与流式传输设计', '后端架构', '安全处理大文件上传、分片/流式读取与权限校验', 19.00, 1 UNION ALL
    SELECT '接口鉴权与会话安全实践', '后端架构', '构建基于 Token 的身份认证、角色隔离与访问控制', 29.00, 1 UNION ALL

    -- 4. 前端与交互（5门）
    SELECT '现代前端工程化与组件设计', '前端与交互', '掌握组件抽象、状态流转与可维护的页面架构', 0.00, 1 UNION ALL
    SELECT '数据可视化与图表交互', '前端与交互', '用清晰图表呈现统计趋势、分布对比与多维指标', 19.00, 1 UNION ALL
    SELECT '交互动效与微反馈设计', '前端与交互', '通过过渡动画与即时反馈提升操作直观感', 0.00, 1 UNION ALL
    SELECT '移动端信息架构与可用性', '前端与交互', '优化层级导航、表单体验与长列表浏览效率', 19.00, 1 UNION ALL
    SELECT '设计系统与主题规范落地', '前端与交互', '统一色彩、字号、圆角与间距，打造一致视觉体验', 19.00, 1 UNION ALL

    -- 5. 计算机基础（5门）
    SELECT '操作系统核心原理与进程调度', '计算机基础', '理解进程线程、内存管理、文件系统与并发同步', 29.00, 1 UNION ALL
    SELECT '计算机网络与 HTTP 协议', '计算机基础', '掌握 TCP 三次握手、DNS 解析、状态码与抓包排查', 0.00, 1 UNION ALL
    SELECT '编译原理与词法语法分析', '计算机基础', '了解词法扫描、语法树构建与中间代码生成过程', 39.00, 1 UNION ALL
    SELECT 'Linux 命令行与系统运维', '计算机基础', '熟练使用常用命令、进程排查、权限与脚本自动化', 0.00, 1 UNION ALL
    SELECT '二进制结构与程序安全基础', '计算机基础', '认识可执行文件格式、段表导入表与常见安全风险', 39.00, 1 UNION ALL

    -- 6. 数据与算法（5门）
    SELECT '数据结构与经典算法精讲', '数据与算法', '巩固链表、栈队列、树、图、搜索与动态规划', 0.00, 1 UNION ALL
    SELECT '数值建模与仿真计算入门', '数据与算法', '使用离散化与数值求解方法模拟动态变化过程', 29.00, 1 UNION ALL
    SELECT '海量数据处理与批流思路', '数据与算法', '掌握分区、聚合统计与大数据处理常见模式', 39.00, 1 UNION ALL
    SELECT '实验设计与指标评估方法', '数据与算法', '科学划分数据集、对比基线模型与分析误差来源', 19.00, 1 UNION ALL
    SELECT '代码重构与工程质量提升', '数据与算法', '消除重复逻辑、拆分复杂模块并提升可读性', 0.00, 1
) AS seed(title, category, description, price, is_published)
WHERE NOT EXISTS (
    SELECT 1 FROM courses existing WHERE existing.title = seed.title
);
