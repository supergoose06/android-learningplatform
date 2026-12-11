-- 1. 用户与会话表
CREATE TABLE IF NOT EXISTS platform_users (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    username VARCHAR(80) NOT NULL UNIQUE,
    password_hash VARCHAR(150) NOT NULL,
    role VARCHAR(12) NOT NULL
);

CREATE TABLE IF NOT EXISTS platform_sessions (
    token CHAR(36) PRIMARY KEY,
    user_id BIGINT NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    INDEX idx_platform_sessions_user (user_id)
);

-- 2. 课程、课时、选课、资料、进度与讨论表
CREATE TABLE IF NOT EXISTS courses (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    title VARCHAR(200) NOT NULL UNIQUE,
    category VARCHAR(64) NOT NULL,
    description VARCHAR(1000),
    price DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    is_published TINYINT NOT NULL DEFAULT 1,
    INDEX idx_courses_category_pub (category, is_published)
);

CREATE TABLE IF NOT EXISTS lessons (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    course_id BIGINT NOT NULL,
    module_id INT NOT NULL,
    module_name VARCHAR(200) NOT NULL,
    title VARCHAR(200) NOT NULL,
    video_url VARCHAR(500) NOT NULL DEFAULT '',
    duration_sec INT NOT NULL DEFAULT 0,
    sort_order INT NOT NULL DEFAULT 1,
    UNIQUE KEY uk_lessons_course_module_sort (course_id, module_id, sort_order),
    INDEX idx_lessons_course_module (course_id, module_id)
);

CREATE TABLE IF NOT EXISTS platform_enrollments (
    user_id BIGINT NOT NULL,
    course_id BIGINT NOT NULL,
    `mode` VARCHAR(16) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, course_id),
    INDEX idx_enrollments_course (course_id)
);

CREATE TABLE IF NOT EXISTS platform_materials (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    course_id BIGINT NOT NULL,
    title VARCHAR(200) NOT NULL,
    file_key CHAR(36) NOT NULL UNIQUE,
    INDEX idx_materials_course (course_id)
);

CREATE TABLE IF NOT EXISTS platform_progress (
    user_id BIGINT NOT NULL,
    course_id BIGINT NOT NULL,
    lesson_id BIGINT NOT NULL,
    watched_sec INT NOT NULL DEFAULT 0,
    is_completed TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (user_id, course_id, lesson_id)
);

CREATE TABLE IF NOT EXISTS platform_discussion (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    course_id BIGINT NOT NULL,
    module_id INT NOT NULL,
    author_id BIGINT NOT NULL,
    parent_id BIGINT NULL,
    body VARCHAR(2000) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX platform_discussion_module (course_id, module_id, id)
);

-- 3. 预置演示学生账号（幂等写入）
INSERT INTO platform_users (username, password_hash, role)
SELECT 'student_demo', 'c2FsdA==:aGFzaA==', 'STUDENT'
WHERE NOT EXISTS (
    SELECT 1 FROM platform_users WHERE username = 'student_demo'
);

-- 4. 写入 30 门多类别课程（按 title 唯一键做幂等写入，避免重复或 ID 漂移）
INSERT INTO courses (title, category, description, price, is_published)
VALUES
    -- 移动开发（3门）
    ('Kotlin 与 Compose 实战', '移动开发', '从零构建现代化声明式 Android 界面与状态管理', 0.00, 1),
    ('Jetpack 架构组件进阶', '移动开发', '深入掌握 ViewModel、StateFlow、Room 与导航设计', 29.00, 1),
    ('Media3 音视频与流媒体开发', '移动开发', '实现本地/网络视频播放、进度同步与自定义播放控制', 19.00, 1),
    -- 人工智能（3门）
    ('机器学习核心算法与实践', '人工智能', '系统理解监督学习、正则化、树模型与特征工程', 39.00, 1),
    ('PyTorch 深度学习入门', '人工智能', '掌握张量计算、自动求导、训练循环与模型保存', 29.00, 1),
    ('计算机视觉与图像分割', '人工智能', '学习卷积网络、目标检测与像素级语义分割方法', 49.00, 1),
    -- 后端架构（3门）
    ('Spring Boot 服务端开发实战', '后端架构', '快速搭建高可用 RESTful 接口、参数校验与统一异常处理', 0.00, 1),
    ('MySQL 索引调优与事务机制', '后端架构', '剖析 B+ 树索引、执行计划、锁机制与隔离级别', 39.00, 1),
    ('Redis 缓存架构与高并发设计', '后端架构', '解决缓存穿透、雪崩、分布式锁与热点 Key 问题', 29.00, 1),
    -- 前端与交互（3门）
    ('现代前端工程化与组件设计', '前端与交互', '掌握组件抽象、状态流转与可维护的页面架构', 0.00, 1),
    ('数据可视化与图表交互', '前端与交互', '用清晰图表呈现统计趋势、分布对比与多维指标', 19.00, 1),
    ('交互动效与微反馈设计', '前端与交互', '通过过渡动画与即时反馈提升操作直观感', 0.00, 1),
    -- 计算机基础（3门）
    ('操作系统核心原理与进程调度', '计算机基础', '理解进程线程、内存管理、文件系统与并发同步', 29.00, 1),
    ('计算机网络与 HTTP 协议', '计算机基础', '掌握 TCP 三次握手、DNS 解析、状态码与抓包排查', 0.00, 1),
    ('Linux 命令行与系统运维', '计算机基础', '熟练使用常用命令、进程排查、权限与脚本自动化', 0.00, 1),
    -- 数据与算法（3门）
    ('数据结构与经典算法精讲', '数据与算法', '巩固链表、栈队列、树、图、搜索与动态规划', 0.00, 1),
    ('数值建模与仿真计算入门', '数据与算法', '使用离散化与数值求解方法模拟动态变化过程', 29.00, 1),
    ('实验设计与指标评估方法', '数据与算法', '科学划分数据集、对比基线模型与分析误差来源', 19.00, 1),
    -- 外语（3门）
    ('大学英语听说与四六级冲刺', '外语', '高频词汇、听力精听技巧与阅读写作实战训练', 0.00, 1),
    ('日语零基础到 N2 进阶', '外语', '五十音图入门、核心语法句型与听力真题解析', 29.00, 1),
    ('商务英语与跨文化交流', '外语', '职场邮件、会议表达与跨文化沟通实务', 19.00, 1),
    -- 思政（3门）
    ('马克思主义基本原理导论', '思政', '系统梳理唯物论、辩证法与政治经济学核心脉络', 0.00, 1),
    ('习近平新时代中国特色社会主义思想概论', '思政', '紧扣时代主题与理论要点，深入理解实践路径', 0.00, 1),
    ('中国近现代史纲要专题', '思政', '按历史脉络梳理重大事件与历史经验启示', 0.00, 1),
    -- 考研（3门）
    ('考研政治核心考点精讲', '考研', '马原、毛中特、史纲、思修与新思想重难点梳理', 39.00, 1),
    ('考研数学高数强化串讲', '考研', '极限、微分中值定理、积分与级数高频题型突破', 49.00, 1),
    ('考研英语阅读与长难句精析', '考研', '长难句拆解、选项特征分析与真题精读方法', 39.00, 1),
    -- 考公（3门）
    ('行测言语理解与判断推理', '考公', '逻辑填空、片段阅读、图形推理与逻辑判断提速技巧', 39.00, 1),
    ('行测资料分析速算技巧', '考公', '截位直除、百化分、基期现期与增长率快速估算', 29.00, 1),
    ('申论热点分析与大作文立意', '考公', '概括归纳、对策分析与策论文/政论文结构搭建', 39.00, 1)
ON DUPLICATE KEY UPDATE
    category = VALUES(category),
    description = VALUES(description),
    price = VALUES(price),
    is_published = VALUES(is_published);

-- 5. 为每门已发布课程插入默认模块第 1 讲（幂等）
INSERT INTO lessons (course_id, module_id, module_name, title, video_url, duration_sec, sort_order)
SELECT c.id, 1, '第一章 课程导论与核心精讲', CONCAT(c.title, ' - 第一讲'), '/videos/demo.mp4', 600, 1
FROM courses c
WHERE c.is_published = 1
  AND NOT EXISTS (
      SELECT 1
      FROM lessons l
      WHERE l.course_id = c.id
        AND l.module_id = 1
        AND l.sort_order = 1
  );

-- 6. 为每门已发布课程预置 2 条初始讨论（幂等）
INSERT INTO platform_discussion (course_id, module_id, author_id, parent_id, body)
SELECT c.id, 1, u.id, NULL, CONCAT('这门「', c.title, '」讲得很清晰，配套资料和结构都很实用！')
FROM courses c
CROSS JOIN (SELECT id FROM platform_users WHERE username = 'student_demo' LIMIT 1) u
WHERE c.is_published = 1
  AND NOT EXISTS (
      SELECT 1
      FROM platform_discussion d
      WHERE d.course_id = c.id
        AND d.module_id = 1
        AND d.author_id = u.id
        AND d.parent_id IS NULL
  );

INSERT INTO platform_discussion (course_id, module_id, author_id, parent_id, body)
SELECT c.id, 1, u.id, NULL, '建议先把第一章导论和基础概念过一遍，再结合资料做练习效果更好。'
FROM courses c
CROSS JOIN (SELECT id FROM platform_users WHERE username = 'student_demo' LIMIT 1) u
WHERE c.is_published = 1
  AND (
      SELECT COUNT(*)
      FROM platform_discussion d
      WHERE d.course_id = c.id
        AND d.module_id = 1
        AND d.author_id = u.id
        AND d.parent_id IS NULL
  ) = 1;