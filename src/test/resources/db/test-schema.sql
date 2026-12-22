-- 测试专用 H2 表结构（仅用于自动化测试，与生产 MySQL 无关）。
CREATE TABLE IF NOT EXISTS app_user (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    email VARCHAR(254) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    display_name VARCHAR(100),
    bio VARCHAR(500),
    avatar_file_key VARCHAR(255),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_app_user PRIMARY KEY (id),
    CONSTRAINT uk_app_user_email UNIQUE (email)
);

CREATE TABLE IF NOT EXISTS stored_file (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id BIGINT UNSIGNED NOT NULL,
    purpose VARCHAR(20) NOT NULL,
    original_name VARCHAR(255) NOT NULL,
    storage_key VARCHAR(255) NOT NULL,
    content_type VARCHAR(100),
    size_bytes BIGINT UNSIGNED NOT NULL,
    sha256 CHAR(64),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_stored_file PRIMARY KEY (id),
    CONSTRAINT uk_stored_file_storage_key UNIQUE (storage_key),
    CONSTRAINT fk_stored_file_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS resume (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id BIGINT UNSIGNED NOT NULL,
    name VARCHAR(100) NOT NULL,
    status VARCHAR(20) NOT NULL,
    source_type VARCHAR(20) NOT NULL,
    file_id BIGINT UNSIGNED NULL,
    raw_text MEDIUMTEXT NULL,
    -- H2 的 JSON 类型会在读回时把内容规范化成带引号的 JSON 字符串，
    -- 与 MySQL 的 JSON 列行为不一致，测试库改用 CLOB 存原始 JSON 文本。
    draft_json CLOB NULL,
    confirmed_json CLOB NULL,
    sections_json CLOB NULL,
    parent_id BIGINT UNSIGNED NULL,
    confirmed_at DATETIME(3) NULL,
    parse_error VARCHAR(1000) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_resume PRIMARY KEY (id),
    CONSTRAINT fk_resume_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS model_call (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id BIGINT UNSIGNED NULL,
    session_id BIGINT UNSIGNED NULL,
    purpose VARCHAR(30) NOT NULL,
    provider VARCHAR(50) NOT NULL,
    model VARCHAR(100) NOT NULL,
    prompt_version VARCHAR(50) NULL,
    request_tokens INT UNSIGNED NOT NULL DEFAULT 0,
    response_tokens INT UNSIGNED NOT NULL DEFAULT 0,
    latency_ms INT UNSIGNED NULL,
    estimated_cost DECIMAL(12, 6) NULL,
    status VARCHAR(20) NOT NULL,
    error_message VARCHAR(2000) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_model_call PRIMARY KEY (id)
);

-- ---------------------------------------------------------------------------
-- 岗位知识树（H2 测试用；放在面试表之前，便于下方直接声明外键）
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS skill_tree (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id BIGINT UNSIGNED NULL,
    direction VARCHAR(50) NOT NULL,
    level VARCHAR(20) NOT NULL,
    name VARCHAR(100) NOT NULL,
    schema_json CLOB NOT NULL,
    source VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL,
    version INT UNSIGNED NOT NULL DEFAULT 1,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_skill_tree PRIMARY KEY (id),
    CONSTRAINT fk_skill_tree_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS knowledge_node (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tree_id BIGINT UNSIGNED NOT NULL,
    parent_id BIGINT UNSIGNED NULL,
    code VARCHAR(100) NOT NULL,
    name VARCHAR(200) NOT NULL,
    aliases_json CLOB NULL,
    node_type VARCHAR(20) NOT NULL,
    attrs_json CLOB NULL,
    sort_order INT UNSIGNED NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_knowledge_node PRIMARY KEY (id),
    CONSTRAINT uk_knowledge_node_tree_code UNIQUE (tree_id, code),
    CONSTRAINT fk_knowledge_node_tree FOREIGN KEY (tree_id) REFERENCES skill_tree(id) ON DELETE CASCADE,
    CONSTRAINT fk_knowledge_node_parent FOREIGN KEY (parent_id) REFERENCES knowledge_node(id) ON DELETE CASCADE
);

-- ---------------------------------------------------------------------------
-- 模拟面试归档表（H2 测试用；JSON 列用 CLOB，与现有 resume 字段一致）
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS interview_session (
    id BIGINT UNSIGNED NOT NULL,
    user_id BIGINT UNSIGNED NOT NULL,
    resume_id BIGINT UNSIGNED NULL,
    skill_tree_id BIGINT UNSIGNED NULL,
    resume_snapshot_json CLOB NOT NULL,
    direction VARCHAR(50) NOT NULL,
    difficulty VARCHAR(20) NOT NULL,
    duration_minutes SMALLINT UNSIGNED NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'CREATED',
    phase VARCHAR(20) NULL,
    budget_json CLOB NOT NULL,
    started_at DATETIME(3) NULL,
    ended_at DATETIME(3) NULL,
    elapsed_seconds INT UNSIGNED NULL,
    main_asked SMALLINT UNSIGNED NOT NULL DEFAULT 0,
    followup_used SMALLINT UNSIGNED NOT NULL DEFAULT 0,
    hint_used SMALLINT UNSIGNED NOT NULL DEFAULT 0,
    model_call_count INT UNSIGNED NOT NULL DEFAULT 0,
    token_used BIGINT UNSIGNED NOT NULL DEFAULT 0,
    end_reason VARCHAR(30) NULL,
    processing TINYINT NOT NULL DEFAULT 0,
    version INT UNSIGNED NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_interview_session PRIMARY KEY (id),
    CONSTRAINT fk_interview_session_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_interview_session_resume FOREIGN KEY (resume_id) REFERENCES resume(id) ON DELETE SET NULL,
    CONSTRAINT fk_interview_session_skill_tree FOREIGN KEY (skill_tree_id)
        REFERENCES skill_tree (id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS interview_plan_item (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    session_id BIGINT UNSIGNED NOT NULL,
    seq SMALLINT UNSIGNED NOT NULL,
    phase VARCHAR(20) NOT NULL,
    source_type VARCHAR(30) NOT NULL,
    source_ref VARCHAR(500) NULL,
    goal VARCHAR(1000) NOT NULL,
    rubric_json CLOB NOT NULL,
    expected_seconds INT UNSIGNED NOT NULL,
    max_followups TINYINT UNSIGNED NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    module VARCHAR(50) NULL,
    knowledge_point VARCHAR(200) NULL,
    knowledge_node_id BIGINT UNSIGNED NULL,
    difficulty TINYINT UNSIGNED NULL,
    allow_follow_up BOOLEAN NOT NULL DEFAULT TRUE,
    follow_up_pool_json CLOB NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_interview_plan_item PRIMARY KEY (id),
    CONSTRAINT uk_plan_item_session_seq UNIQUE (session_id, seq),
    CONSTRAINT fk_plan_item_session FOREIGN KEY (session_id)
        REFERENCES interview_session(id) ON DELETE CASCADE,
    CONSTRAINT fk_interview_plan_item_knowledge_node FOREIGN KEY (knowledge_node_id)
        REFERENCES knowledge_node (id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS interview_turn (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    session_id BIGINT UNSIGNED NOT NULL,
    plan_item_id BIGINT UNSIGNED NULL,
    seq INT UNSIGNED NOT NULL,
    role VARCHAR(20) NOT NULL,
    turn_type VARCHAR(20) NOT NULL,
    content CLOB NULL,
    client_message_id VARCHAR(64) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    followup_direction VARCHAR(200) NULL,
    CONSTRAINT pk_interview_turn PRIMARY KEY (id),
    CONSTRAINT uk_turn_session_seq UNIQUE (session_id, seq),
    CONSTRAINT uk_turn_session_client_msg UNIQUE (session_id, client_message_id),
    CONSTRAINT fk_turn_session FOREIGN KEY (session_id)
        REFERENCES interview_session(id) ON DELETE CASCADE,
    CONSTRAINT fk_turn_plan_item FOREIGN KEY (plan_item_id)
        REFERENCES interview_plan_item(id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS turn_evaluation (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    session_id BIGINT UNSIGNED NOT NULL,
    turn_id BIGINT UNSIGNED NOT NULL,
    plan_item_id BIGINT UNSIGNED NULL,
    hit_points_json CLOB NULL,
    missed_points_json CLOB NULL,
    evidence_json CLOB NULL,
    signals_json CLOB NULL,
    suggested_action VARCHAR(20) NULL,
    followup_intent VARCHAR(500) NULL,
    schema_version VARCHAR(20) NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    score TINYINT UNSIGNED NULL,
    action_taken VARCHAR(20) NULL,
    CONSTRAINT pk_turn_evaluation PRIMARY KEY (id),
    CONSTRAINT uk_turn_eval_turn UNIQUE (turn_id),
    CONSTRAINT fk_turn_eval_session FOREIGN KEY (session_id)
        REFERENCES interview_session(id) ON DELETE CASCADE,
    CONSTRAINT fk_turn_eval_turn FOREIGN KEY (turn_id)
        REFERENCES interview_turn(id) ON DELETE CASCADE,
    CONSTRAINT fk_turn_eval_plan_item FOREIGN KEY (plan_item_id)
        REFERENCES interview_plan_item(id) ON DELETE SET NULL
);

-- ---------------------------------------------------------------------------
-- 报告分析（H2 测试用；JSON 列用 CLOB，与现有 resume 字段一致）
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS report (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    session_id BIGINT UNSIGNED NOT NULL,
    user_id BIGINT UNSIGNED NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    summary CLOB NULL,
    technical_json CLOB NULL,
    soft_skill_json CLOB NULL,
    per_question_json CLOB NULL,
    improvements_json CLOB NULL,
    completeness_note VARCHAR(1000) NULL,
    model_name VARCHAR(100) NULL,
    prompt_version VARCHAR(50) NULL,
    error_message VARCHAR(2000) NULL,
    generated_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_report PRIMARY KEY (id),
    CONSTRAINT uk_report_session UNIQUE (session_id),
    CONSTRAINT fk_report_session FOREIGN KEY (session_id) REFERENCES interview_session(id) ON DELETE CASCADE,
    CONSTRAINT fk_report_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS report_job (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    session_id BIGINT UNSIGNED NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    attempt TINYINT UNSIGNED NOT NULL DEFAULT 0,
    max_attempt TINYINT UNSIGNED NOT NULL DEFAULT 3,
    next_run_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    locked_at DATETIME(3) NULL,
    locked_by VARCHAR(100) NULL,
    last_error VARCHAR(2000) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_report_job PRIMARY KEY (id),
    CONSTRAINT uk_report_job_session UNIQUE (session_id),
    CONSTRAINT fk_report_job_session FOREIGN KEY (session_id) REFERENCES interview_session(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS report_job_step (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    session_id BIGINT UNSIGNED NOT NULL,
    step_key VARCHAR(64) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    attempt TINYINT UNSIGNED NOT NULL DEFAULT 0,
    result_json CLOB NULL,
    error_message VARCHAR(2000) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_report_job_step PRIMARY KEY (id),
    CONSTRAINT uk_report_job_step UNIQUE (session_id, step_key),
    CONSTRAINT fk_report_job_step_session FOREIGN KEY (session_id) REFERENCES interview_session(id) ON DELETE CASCADE
);

-- ---------------------------------------------------------------------------
-- 个人模型接入（H2 测试用）
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS user_ai_provider (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id BIGINT UNSIGNED NOT NULL,
    provider VARCHAR(50) NOT NULL,
    base_url VARCHAR(500) NOT NULL,
    model VARCHAR(100) NOT NULL,
    encrypted_api_key TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'UNVERIFIED',
    last_tested_at DATETIME(3) NULL,
    is_active TINYINT NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_user_ai_provider PRIMARY KEY (id),
    CONSTRAINT uk_user_ai_provider UNIQUE (user_id, provider),
    CONSTRAINT fk_user_ai_provider_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
);

-- 种子数据用「不存在才插入」：测试共用一个命名内存库，本脚本每个上下文都会执行一遍
INSERT INTO `skill_tree` (`id`, `user_id`, `direction`, `level`, `name`, `schema_json`, `source`, `status`, `version`)
SELECT * FROM (VALUES (1, CAST(NULL AS BIGINT), 'JAVA_BACKEND', 'GENERAL', 'Java 后端开发',
        '{"attrFields":[{"key":"corePoints","label":"核心要点","type":"list"},{"key":"commonQuestions","label":"常见考法","type":"list"}]}',
        'BUILTIN', 'ACTIVE', 1))
WHERE NOT EXISTS (SELECT 1 FROM `skill_tree` WHERE `id` = 1);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`)
SELECT * FROM (VALUES (1,  1, NULL, 'JAVA_BASIC',   'Java 基础',           NULL, 'CATEGORY', NULL, 1),
(2,  1, NULL, 'COLLECTION',   '集合',                NULL, 'CATEGORY', NULL, 2),
(3,  1, NULL, 'CONCURRENCY',  '并发编程',            NULL, 'CATEGORY', NULL, 3),
(4,  1, NULL, 'JVM',          'JVM',                 NULL, 'CATEGORY', NULL, 4),
(5,  1, NULL, 'SPRING',       'Spring 生态',         NULL, 'CATEGORY', NULL, 5),
(6,  1, NULL, 'MYSQL',        'MySQL',               NULL, 'CATEGORY', NULL, 6),
(7,  1, NULL, 'REDIS',        'Redis',               NULL, 'CATEGORY', NULL, 7),
(8,  1, NULL, 'MQ',           '消息队列',            NULL, 'CATEGORY', NULL, 8),
(9,  1, NULL, 'DISTRIBUTED',  '分布式',              NULL, 'CATEGORY', NULL, 9),
(10, 1, NULL, 'NETWORK',      '计算机网络',          NULL, 'CATEGORY', NULL, 10),
(11, 1, NULL, 'OS',           '操作系统',            NULL, 'CATEGORY', NULL, 11),
(12, 1, NULL, 'DESIGN',       '设计模式与系统设计',  NULL, 'CATEGORY', NULL, 12))
WHERE NOT EXISTS (SELECT 1 FROM `knowledge_node` WHERE `id` = 1);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`)
SELECT * FROM (VALUES (101, 1, 1, 'JAVA_BASIC.OOP', '面向对象三大特性', NULL, 'LEAF', '{"corePoints":["封装隐藏实现细节","继承实现复用与扩展","多态：父类引用指向子类对象，运行时绑定"]}', 1),
(102, 1, 1, 'JAVA_BASIC.INTERFACE_ABSTRACT', '接口与抽象类', NULL, 'LEAF', '{"corePoints":["接口定义行为契约，可多实现","抽象类可含状态与构造方法","Java 8 默认方法与接口演进"]}', 2),
(103, 1, 1, 'JAVA_BASIC.EXCEPTION', '异常体系与处理', NULL, 'LEAF', '{"corePoints":["受检与非受检异常的区别","try-with-resources 与异常链","不吞异常、不用异常控制流程"]}', 3),
(104, 1, 1, 'JAVA_BASIC.GENERICS', '泛型与类型擦除', NULL, 'LEAF', '{"corePoints":["编译期类型检查","类型擦除与桥方法","通配符 extends/super 与 PECS"]}', 4),
(105, 1, 1, 'JAVA_BASIC.REFLECTION', '反射机制', NULL, 'LEAF', '{"corePoints":["运行时获取类结构并调用","性能开销与 setAccessible","在 Spring 等框架中的应用"]}', 5),
(106, 1, 1, 'JAVA_BASIC.ANNOTATION', '注解与原理', NULL, 'LEAF', '{"corePoints":["保留策略 SOURCE/CLASS/RUNTIME","元注解与自定义注解","反射读取运行时注解"]}', 6),
(107, 1, 1, 'JAVA_BASIC.STRING', 'String 与不可变性', NULL, 'LEAF', '{"corePoints":["不可变设计与字符串常量池","StringBuilder 与 StringBuffer","intern 与拼接优化"]}', 7),
(108, 1, 1, 'JAVA_BASIC.JAVA8', 'Lambda 与 Stream', NULL, 'LEAF', '{"corePoints":["Lambda 与函数式接口","中间操作惰性求值、终端操作触发","Optional 避免空指针"]}', 8),
(109, 1, 1, 'JAVA_BASIC.EQUALS_HASHCODE', 'equals 与 hashCode 契约', NULL, 'LEAF', '{"corePoints":["equals 自反对称传递一致","相等对象 hashCode 必须相等","违反契约对哈希容器的影响"]}', 9),
(110, 1, 1, 'JAVA_BASIC.COPY', '深拷贝与浅拷贝', NULL, 'LEAF', '{"corePoints":["浅拷贝只复制引用","深拷贝递归复制对象图","序列化与 clone 实现方式"]}', 10))
WHERE NOT EXISTS (SELECT 1 FROM `knowledge_node` WHERE `id` = 101);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`)
SELECT * FROM (VALUES (201, 1, 2, 'COLLECTION.FRAMEWORK', '集合框架体系', NULL, 'LEAF', '{"corePoints":["Collection 与 Map 两大体系","List/Set/Queue 特性对比","常用实现类的选型"]}', 1),
(202, 1, 2, 'COLLECTION.ARRAYLIST', 'ArrayList 原理与扩容', NULL, 'LEAF', '{"corePoints":["数组存储，随机访问 O(1)","1.5 倍扩容与数组拷贝","线程不安全与 fail-fast"]}', 2),
(203, 1, 2, 'COLLECTION.LINKEDLIST', 'LinkedList 原理', NULL, 'LEAF', '{"corePoints":["双向链表结构","头尾操作 O(1)、随机访问 O(n)","同时实现 Deque 可作队列"]}', 3),
(204, 1, 2, 'COLLECTION.HASHMAP', 'HashMap 原理与扩容', '["哈希表"]', 'LEAF', '{"corePoints":["数组+链表+红黑树","哈希扰动与下标计算","2 倍扩容、树化阈值 8、负载因子 0.75"]}', 4),
(205, 1, 2, 'COLLECTION.CONCURRENT_HASHMAP', 'ConcurrentHashMap 原理', NULL, 'LEAF', '{"corePoints":["JDK8 CAS+synchronized 分段思路","读操作无锁","baseCount+CounterCell 计数"]}', 5),
(206, 1, 2, 'COLLECTION.SET', 'HashSet 与 TreeSet', NULL, 'LEAF', '{"corePoints":["HashSet 基于 HashMap","TreeSet 红黑树有序","LinkedHashSet 保持插入序"]}', 6),
(207, 1, 2, 'COLLECTION.ITERATOR', '迭代器与 fail-fast', NULL, 'LEAF', '{"corePoints":["迭代器统一遍历方式","modCount 与快速失败","用迭代器 remove 避免并发修改异常"]}', 7),
(208, 1, 2, 'COLLECTION.COPY_ON_WRITE', 'CopyOnWriteArrayList', NULL, 'LEAF', '{"corePoints":["写时复制、读无锁","适合读多写少","迭代器弱一致性"]}', 8))
WHERE NOT EXISTS (SELECT 1 FROM `knowledge_node` WHERE `id` = 201);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`)
SELECT * FROM (VALUES (301, 1, 3, 'CONCURRENCY.THREAD_LIFECYCLE', '线程生命周期与状态', NULL, 'LEAF', '{"corePoints":["六种线程状态及转换","sleep/wait/yield 区别","中断机制与中断标志"]}', 1),
(302, 1, 3, 'CONCURRENCY.SYNCHRONIZED', 'synchronized 与锁升级', NULL, 'LEAF', '{"corePoints":["对象头 Mark Word","偏向锁→轻量级锁→重量级锁","monitor 进入退出机制"]}', 2),
(303, 1, 3, 'CONCURRENCY.VOLATILE', 'volatile 与可见性', NULL, 'LEAF', '{"corePoints":["可见性与 happens-before","禁止指令重排","不保证原子性"]}', 3),
(304, 1, 3, 'CONCURRENCY.CAS', 'CAS 与原子类', NULL, 'LEAF', '{"corePoints":["比较并交换原子指令","ABA 问题与版本号解决","自旋开销与 LongAdder"]}', 4),
(305, 1, 3, 'CONCURRENCY.AQS', 'AQS 原理', NULL, 'LEAF', '{"corePoints":["state 与 CLH 等待队列","独占与共享模式","ReentrantLock/Semaphore 的基础"]}', 5),
(306, 1, 3, 'CONCURRENCY.LOCK', 'ReentrantLock 与 Condition', NULL, 'LEAF', '{"corePoints":["与 synchronized 的对比","公平锁与非公平锁","Condition 精确唤醒"]}', 6),
(307, 1, 3, 'CONCURRENCY.THREAD_POOL', '线程池原理与参数', NULL, 'LEAF', '{"corePoints":["核心参数与任务执行流程","四种拒绝策略","Executors 工厂方法的隐患"]}', 7),
(308, 1, 3, 'CONCURRENCY.THREADLOCAL', 'ThreadLocal 与内存泄漏', NULL, 'LEAF', '{"corePoints":["线程本地变量表","弱引用 key 与泄漏成因","用完 remove、线程池场景注意"]}', 8),
(309, 1, 3, 'CONCURRENCY.DEADLOCK', '死锁与排查', NULL, 'LEAF', '{"corePoints":["四个必要条件","jstack/arthas 定位","按序加锁等预防手段"]}', 9),
(310, 1, 3, 'CONCURRENCY.TOOLS', '并发工具类', NULL, 'LEAF', '{"corePoints":["CountDownLatch 一次性计数","CyclicBarrier 可复用屏障","Semaphore 限流"]}', 10))
WHERE NOT EXISTS (SELECT 1 FROM `knowledge_node` WHERE `id` = 301);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`)
SELECT * FROM (VALUES (401, 1, 4, 'JVM.MEMORY', '运行时数据区', NULL, 'LEAF', '{"corePoints":["堆/栈/方法区/程序计数器","元空间替代永久代","直接内存与溢出场景"]}', 1),
(402, 1, 4, 'JVM.CLASSLOADER', '类加载与双亲委派', NULL, 'LEAF', '{"corePoints":["加载-链接-初始化","双亲委派模型","SPI/Tomcat 打破委派"]}', 2),
(403, 1, 4, 'JVM.GC_ALGORITHM', '垃圾回收算法', NULL, 'LEAF', '{"corePoints":["标记清除/标记复制/标记整理","分代收集假说","STW 与安全点"]}', 3),
(404, 1, 4, 'JVM.GC_COLLECTORS', '常见垃圾收集器', NULL, 'LEAF', '{"corePoints":["CMS 并发与浮动垃圾","G1 分区与停顿预测","ZGC 着色指针与读屏障"]}', 4),
(405, 1, 4, 'JVM.OOM', 'OOM 排查与参数', NULL, 'LEAF', '{"corePoints":["常见 OOM 类型","堆 dump 与 MAT 分析","-Xmx 与 HeapDumpOnOutOfMemoryError"]}', 5),
(406, 1, 4, 'JVM.JMM', 'Java 内存模型', NULL, 'LEAF', '{"corePoints":["主内存与工作内存","happens-before 规则","重排序与内存屏障"]}', 6),
(407, 1, 4, 'JVM.BYTECODE', '字节码与类文件', NULL, 'LEAF', '{"corePoints":["类文件结构","常见指令集","javap 与 ASM"]}', 7),
(408, 1, 4, 'JVM.JIT', 'JIT 与逃逸分析', NULL, 'LEAF', '{"corePoints":["热点探测与分层编译","方法内联与逃逸分析","标量替换与锁消除"]}', 8))
WHERE NOT EXISTS (SELECT 1 FROM `knowledge_node` WHERE `id` = 401);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`)
SELECT * FROM (VALUES (501, 1, 5, 'SPRING.IOC', 'IoC 与依赖注入', NULL, 'LEAF', '{"corePoints":["控制反转思想","三种注入方式","BeanFactory 与 ApplicationContext"]}', 1),
(502, 1, 5, 'SPRING.BEAN_LIFECYCLE', 'Bean 生命周期', NULL, 'LEAF', '{"corePoints":["实例化-属性注入-初始化-销毁","BeanPostProcessor 扩展点","Aware 回调与初始化方法"]}', 2),
(503, 1, 5, 'SPRING.AOP', 'AOP 与动态代理', NULL, 'LEAF', '{"corePoints":["JDK 代理与 CGLIB","切面织入时机","自调用失效场景"]}', 3),
(504, 1, 5, 'SPRING.TRANSACTION', '事务原理与失效', NULL, 'LEAF', '{"corePoints":["传播行为 REQUIRED/REQUIRES_NEW","自调用/非 public/异常被吞等失效场景","隔离级别与回滚规则"]}', 4),
(505, 1, 5, 'SPRING.CIRCULAR_DEPENDENCY', '循环依赖与三级缓存', NULL, 'LEAF', '{"corePoints":["三级缓存结构","第三级缓存与 AOP 代理","构造器注入无法解决"]}', 5),
(506, 1, 5, 'SPRING.MVC', 'Spring MVC 请求流程', NULL, 'LEAF', '{"corePoints":["DispatcherServlet 处理流程","参数解析器与返回值处理","拦截器与过滤器区别"]}', 6),
(507, 1, 5, 'SPRING.AUTO_CONFIG', 'Spring Boot 自动装配', NULL, 'LEAF', '{"corePoints":["@EnableAutoConfiguration 与 SPI","条件注解","starter 机制"]}', 7),
(508, 1, 5, 'SPRING.PATTERNS', 'Spring 中的设计模式', NULL, 'LEAF', '{"corePoints":["工厂：BeanFactory","代理：AOP","模板：JdbcTemplate、观察者：事件"]}', 8))
WHERE NOT EXISTS (SELECT 1 FROM `knowledge_node` WHERE `id` = 501);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`)
SELECT * FROM (VALUES (601, 1, 6, 'MYSQL.INDEX_STRUCTURE', '索引数据结构', '["B+树"]', 'LEAF', '{"corePoints":["B+ 树与 B 树区别","叶子节点链表利于范围查询","树高与磁盘 IO 次数"]}', 1),
(602, 1, 6, 'MYSQL.INDEX_TYPES', '聚簇索引与二级索引', NULL, 'LEAF', '{"corePoints":["聚簇索引叶子存整行","二级索引回表与覆盖索引","最左前缀原则"]}', 2),
(603, 1, 6, 'MYSQL.TRANSACTION', '事务与隔离级别', NULL, 'LEAF', '{"corePoints":["ACID 特性","四种隔离级别与并发问题","MVCC 与锁的配合"]}', 3),
(604, 1, 6, 'MYSQL.MVCC', 'MVCC 原理', NULL, 'LEAF', '{"corePoints":["隐藏列与 undo 版本链","ReadView 可见性判断","RC 与 RR 生成 ReadView 时机"]}', 4),
(605, 1, 6, 'MYSQL.LOCK', '锁机制', NULL, 'LEAF', '{"corePoints":["行锁/间隙锁/临键锁","意向锁的作用","RR 下加锁规则分析"]}', 5),
(606, 1, 6, 'MYSQL.SQL_OPTIMIZATION', 'SQL 优化与执行计划', NULL, 'LEAF', '{"corePoints":["EXPLAIN 关键字段","索引失效场景","深分页与 join 优化"]}', 6),
(607, 1, 6, 'MYSQL.LOG', 'redo/undo/binlog', NULL, 'LEAF', '{"corePoints":["redo 保证持久性 WAL","undo 保证原子性与 MVCC","binlog 与两阶段提交"]}', 7),
(608, 1, 6, 'MYSQL.REPLICATION', '主从复制与高可用', NULL, 'LEAF', '{"corePoints":["异步与半同步复制","主从延迟与并行复制","读写分离与故障转移"]}', 8),
(609, 1, 6, 'MYSQL.SHARDING', '分库分表', NULL, 'LEAF', '{"corePoints":["垂直与水平拆分","分片键选择与跨片查询","扩容迁移方案"]}', 9))
WHERE NOT EXISTS (SELECT 1 FROM `knowledge_node` WHERE `id` = 601);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`)
SELECT * FROM (VALUES (701, 1, 7, 'REDIS.DATA_TYPES', '数据结构与场景', NULL, 'LEAF', '{"corePoints":["五种基本类型与典型场景","zset 排行榜实现","Bitmap/HyperLogLog 统计"]}', 1),
(702, 1, 7, 'REDIS.PERSISTENCE', '持久化 RDB/AOF', NULL, 'LEAF', '{"corePoints":["RDB 快照与 fork","AOF 重写与刷盘策略","混合持久化"]}', 2),
(703, 1, 7, 'REDIS.CACHE_PROBLEMS', '穿透/击穿/雪崩', NULL, 'LEAF', '{"corePoints":["穿透：布隆过滤器/空值缓存","击穿：互斥锁/逻辑过期","雪崩：过期时间打散"]}', 3),
(704, 1, 7, 'REDIS.CONSISTENCY', '缓存一致性', NULL, 'LEAF', '{"corePoints":["Cache-Aside 模式","延迟双删","订阅 binlog 异步更新"]}', 4),
(705, 1, 7, 'REDIS.DISTRIBUTED_LOCK', 'Redis 分布式锁', NULL, 'LEAF', '{"corePoints":["SET NX EX 原子加锁","Redisson 看门狗续期","RedLock 争议"]}', 5),
(706, 1, 7, 'REDIS.EVICTION', '过期与内存淘汰', NULL, 'LEAF', '{"corePoints":["惰性删除+定期删除","八种淘汰策略","近似 LRU/LFU"]}', 6),
(707, 1, 7, 'REDIS.CLUSTER', '集群与主从', NULL, 'LEAF', '{"corePoints":["主从复制与哨兵","Cluster 16384 槽","MOVED/ASK 重定向"]}', 7),
(708, 1, 7, 'REDIS.INTERNAL', '底层数据结构', NULL, 'LEAF', '{"corePoints":["SDS 动态字符串","跳表与红黑树取舍","压缩列表与 listpack"]}', 8))
WHERE NOT EXISTS (SELECT 1 FROM `knowledge_node` WHERE `id` = 701);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`)
SELECT * FROM (VALUES (801, 1, 8, 'MQ.ROLE', '消息队列作用与选型', NULL, 'LEAF', '{"corePoints":["解耦/异步/削峰","引入后的一致性与复杂度代价","主流 MQ 选型维度"]}', 1),
(802, 1, 8, 'MQ.KAFKA', 'Kafka 架构与高吞吐', NULL, 'LEAF', '{"corePoints":["分区与副本 ISR","顺序写盘与零拷贝","高吞吐设计要点"]}', 2),
(803, 1, 8, 'MQ.RELIABILITY', '消息可靠性', NULL, 'LEAF', '{"corePoints":["生产端 acks 机制","broker 副本与刷盘","消费端手动提交位移"]}', 3),
(804, 1, 8, 'MQ.ORDER', '顺序消息', NULL, 'LEAF', '{"corePoints":["全局有序与分区有序","单分区单消费者","顺序与吞吐的权衡"]}', 4),
(805, 1, 8, 'MQ.IDEMPOTENT', '重复消费与幂等', NULL, 'LEAF', '{"corePoints":["唯一 ID+去重表","业务状态机幂等","exactly-once 语义边界"]}', 5),
(806, 1, 8, 'MQ.BACKLOG', '消息堆积处理', NULL, 'LEAF', '{"corePoints":["紧急扩容消费者","非核心链路降级","定位消费瓶颈"]}', 6),
(807, 1, 8, 'MQ.COMPARE', '主流 MQ 对比', NULL, 'LEAF', '{"corePoints":["Kafka/RocketMQ/RabbitMQ","吞吐/延迟/功能对比","按业务场景选型"]}', 7))
WHERE NOT EXISTS (SELECT 1 FROM `knowledge_node` WHERE `id` = 801);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`)
SELECT * FROM (VALUES (901, 1, 9, 'DISTRIBUTED.CAP', 'CAP 与 BASE', NULL, 'LEAF', '{"corePoints":["一致性/可用性/分区容错","BASE 理论","CP 与 AP 的取舍"]}', 1),
(902, 1, 9, 'DISTRIBUTED.TRANSACTION', '分布式事务', NULL, 'LEAF', '{"corePoints":["2PC 阻塞问题","TCC 三阶段","Saga 补偿与本地消息表"]}', 2),
(903, 1, 9, 'DISTRIBUTED.ID', '分布式 ID', NULL, 'LEAF', '{"corePoints":["UUID 的缺点","雪花算法与时钟回拨","号段模式"]}', 3),
(904, 1, 9, 'DISTRIBUTED.LOCK', '分布式锁实现对比', NULL, 'LEAF', '{"corePoints":["Redis 与 ZooKeeper 实现","临时顺序节点","fencing token"]}', 4),
(905, 1, 9, 'DISTRIBUTED.REGISTRY', '服务注册与发现', NULL, 'LEAF', '{"corePoints":["临时节点与健康检查","Nacos/Eureka/ZK 对比","CAP 取舍"]}', 5),
(906, 1, 9, 'DISTRIBUTED.LOAD_BALANCE', '负载均衡算法', NULL, 'LEAF', '{"corePoints":["轮询/加权/一致性哈希","虚拟节点","最少连接"]}', 6),
(907, 1, 9, 'DISTRIBUTED.RESILIENCE', '限流/熔断/降级', NULL, 'LEAF', '{"corePoints":["计数器/滑动窗口/令牌桶/漏桶","熔断三状态","降级策略"]}', 7),
(908, 1, 9, 'DISTRIBUTED.RPC', 'RPC 原理', NULL, 'LEAF', '{"corePoints":["动态代理与序列化","Netty 通信模型","与 HTTP 的关系"]}', 8))
WHERE NOT EXISTS (SELECT 1 FROM `knowledge_node` WHERE `id` = 901);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`)
SELECT * FROM (VALUES (1001, 1, 10, 'NETWORK.MODEL', 'OSI 与 TCP/IP 模型', NULL, 'LEAF', '{"corePoints":["七层与四层模型","封装与解封装","各层典型协议与设备"]}', 1),
(1002, 1, 10, 'NETWORK.TCP', '三次握手四次挥手', NULL, 'LEAF', '{"corePoints":["三次握手防历史连接","四次挥手与 TIME_WAIT","SYN flood 攻击"]}', 2),
(1003, 1, 10, 'NETWORK.RELIABILITY', 'TCP 可靠性机制', NULL, 'LEAF', '{"corePoints":["序号确认与超时重传","快速重传","滑动窗口与拥塞控制四算法"]}', 3),
(1004, 1, 10, 'NETWORK.HTTP', 'HTTP 与 HTTPS', NULL, 'LEAF', '{"corePoints":["TLS 握手过程","对称+非对称混合加密","证书链校验"]}', 4),
(1005, 1, 10, 'NETWORK.HTTP_VERSIONS', 'HTTP 版本演进', NULL, 'LEAF', '{"corePoints":["1.1 长连接与队头阻塞","2 多路复用与头部压缩","3 QUIC 基于 UDP"]}', 5),
(1006, 1, 10, 'NETWORK.AUTH', 'Cookie/Session/Token', NULL, 'LEAF', '{"corePoints":["Cookie 属性与安全标记","Session 集群问题","JWT 结构与刷新"]}', 6),
(1007, 1, 10, 'NETWORK.DNS', 'DNS 解析过程', NULL, 'LEAF', '{"corePoints":["递归与迭代查询","缓存层次","DNS 劫持与 HTTPDNS"]}', 7),
(1008, 1, 10, 'NETWORK.SECURITY', '常见 Web 攻击', NULL, 'LEAF', '{"corePoints":["XSS 类型与输出转义","CSRF token 与 SameSite","SQL 注入与预编译"]}', 8))
WHERE NOT EXISTS (SELECT 1 FROM `knowledge_node` WHERE `id` = 1001);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`)
SELECT * FROM (VALUES (1101, 1, 11, 'OS.PROCESS_THREAD', '进程与线程', NULL, 'LEAF', '{"corePoints":["进程是资源分配单位","线程是调度单位","上下文切换开销"]}', 1),
(1102, 1, 11, 'OS.IPC', '进程间通信', NULL, 'LEAF', '{"corePoints":["管道/消息队列/共享内存/socket","共享内存需配合同步","各方式适用场景"]}', 2),
(1103, 1, 11, 'OS.DEADLOCK', '死锁与银行家算法', NULL, 'LEAF', '{"corePoints":["四个必要条件","银行家算法安全性检查","预防与避免的区别"]}', 3),
(1104, 1, 11, 'OS.VIRTUAL_MEMORY', '虚拟内存与分页', NULL, 'LEAF', '{"corePoints":["页表与 MMU","TLB 加速","缺页中断流程"]}', 4),
(1105, 1, 11, 'OS.PAGE_REPLACEMENT', '页面置换算法', NULL, 'LEAF', '{"corePoints":["OPT/FIFO/LRU/Clock","Belady 异常","LRU 的实现"]}', 5),
(1106, 1, 11, 'OS.IO_MODEL', 'IO 模型', NULL, 'LEAF', '{"corePoints":["BIO/NIO/AIO","select/poll/epoll 区别","Reactor 模式"]}', 6),
(1107, 1, 11, 'OS.SYSCALL', '用户态内核态与系统调用', NULL, 'LEAF', '{"corePoints":["用户态与内核态切换","trap 指令","系统调用表"]}', 7),
(1108, 1, 11, 'OS.FILESYSTEM', '文件系统', NULL, 'LEAF', '{"corePoints":["inode 与目录项","硬链接与软链接","页缓存与写回"]}', 8))
WHERE NOT EXISTS (SELECT 1 FROM `knowledge_node` WHERE `id` = 1101);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`)
SELECT * FROM (VALUES (1201, 1, 12, 'DESIGN.SINGLETON', '单例模式', NULL, 'LEAF', '{"corePoints":["饿汉与懒汉","双重检查锁与 volatile","枚举与静态内部类写法"]}', 1),
(1202, 1, 12, 'DESIGN.FACTORY', '工厂与抽象工厂', NULL, 'LEAF', '{"corePoints":["简单工厂/工厂方法/抽象工厂","创建与使用解耦","Spring BeanFactory 体现"]}', 2),
(1203, 1, 12, 'DESIGN.STRATEGY', '策略模式', NULL, 'LEAF', '{"corePoints":["消除 if-else 分支","与工厂模式配合","Spring 中的策略注入"]}', 3),
(1204, 1, 12, 'DESIGN.OBSERVER', '观察者模式', NULL, 'LEAF', '{"corePoints":["发布订阅解耦","Spring 事件机制","推模型与拉模型"]}', 4),
(1205, 1, 12, 'DESIGN.TEMPLATE', '模板方法模式', NULL, 'LEAF', '{"corePoints":["骨架固定、步骤延迟","钩子方法","JdbcTemplate 实例"]}', 5),
(1206, 1, 12, 'DESIGN.PROXY', '代理模式', NULL, 'LEAF', '{"corePoints":["静态与动态代理","JDK 与 CGLIB","AOP 中的应用"]}', 6),
(1207, 1, 12, 'DESIGN.CHAIN', '责任链模式', NULL, 'LEAF', '{"corePoints":["请求与处理者解耦","Servlet Filter 链","Netty pipeline"]}', 7),
(1208, 1, 12, 'DESIGN.SYSTEM_DESIGN', '系统设计方法论', NULL, 'LEAF', '{"corePoints":["估算与瓶颈定位","缓存/异步/分库分表","高可用：冗余与故障转移"]}', 8))
WHERE NOT EXISTS (SELECT 1 FROM `knowledge_node` WHERE `id` = 1201);


-- 报告知识证据与用户掌握度（V10；H2 测试用；JSON 列用 CLOB）
CREATE TABLE IF NOT EXISTS report_knowledge_assessment (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    report_id BIGINT UNSIGNED NOT NULL,
    session_id BIGINT UNSIGNED NOT NULL,
    plan_item_id BIGINT UNSIGNED NOT NULL,
    knowledge_node_id BIGINT UNSIGNED NOT NULL,
    outcome VARCHAR(20) NOT NULL,
    difficulty TINYINT UNSIGNED NULL,
    followup_count TINYINT UNSIGNED NOT NULL DEFAULT 0,
    hint_used TINYINT NOT NULL DEFAULT 0,
    rubric_hit_rate DECIMAL(5,4) NULL,
    gaps_json CLOB NULL,
    evidence_json CLOB NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_report_knowledge_assessment PRIMARY KEY (id),
    CONSTRAINT fk_ra_report FOREIGN KEY (report_id) REFERENCES report(id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_ra_session ON report_knowledge_assessment (session_id);
CREATE INDEX IF NOT EXISTS idx_ra_node ON report_knowledge_assessment (knowledge_node_id);

CREATE TABLE IF NOT EXISTS user_knowledge_mastery (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id BIGINT UNSIGNED NOT NULL,
    knowledge_node_id BIGINT UNSIGNED NOT NULL,
    level VARCHAR(20) NOT NULL,
    evidence_count INT UNSIGNED NOT NULL DEFAULT 0,
    session_count INT UNSIGNED NOT NULL DEFAULT 0,
    last_session_id BIGINT UNSIGNED NULL,
    last_assessed_at DATETIME(3) NULL,
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_user_knowledge_mastery PRIMARY KEY (id),
    CONSTRAINT uk_mastery_user_node UNIQUE (user_id, knowledge_node_id),
    CONSTRAINT fk_mastery_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_mastery_node FOREIGN KEY (knowledge_node_id) REFERENCES knowledge_node(id) ON DELETE CASCADE
);
