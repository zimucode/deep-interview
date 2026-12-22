# 内置 Java 后端技能树（种子数据草案 v0）

> 状态：**待审核**。审核通过后，补充每个知识点的「核心要点 / 常见考法」，再转成 `V8__add_skill_tree.sql` 的 INSERT 种子。
> 结构：12 个模块（CATEGORY 节点），每个模块 7~10 个知识点（LEAF 节点），共 100 个。
> code 规则：`模块CODE.知识点CODE`，全大写，点分；`knowledge_node` 内 `(tree_id, code)` 唯一，跨版本沿用（重新生成树时沿用旧 code 以保住历史掌握度）。

---

## 1. JAVA_BASIC — Java 基础

| code | 知识点 |
|---|---|
| JAVA_BASIC.OOP | 面向对象三大特性（封装/继承/多态） |
| JAVA_BASIC.INTERFACE_ABSTRACT | 接口与抽象类 |
| JAVA_BASIC.EXCEPTION | 异常体系与处理 |
| JAVA_BASIC.GENERICS | 泛型与类型擦除 |
| JAVA_BASIC.REFLECTION | 反射机制 |
| JAVA_BASIC.ANNOTATION | 注解与原理 |
| JAVA_BASIC.STRING | String 与不可变性 |
| JAVA_BASIC.JAVA8 | Lambda / Stream / Optional |
| JAVA_BASIC.EQUALS_HASHCODE | equals 与 hashCode 契约 |
| JAVA_BASIC.COPY | 深拷贝与浅拷贝 |

## 2. COLLECTION — 集合

| code | 知识点 |
|---|---|
| COLLECTION.FRAMEWORK | 集合框架整体体系 |
| COLLECTION.ARRAYLIST | ArrayList 原理与扩容 |
| COLLECTION.LINKEDLIST | LinkedList 原理 |
| COLLECTION.HASHMAP | HashMap 原理与扩容 |
| COLLECTION.CONCURRENT_HASHMAP | ConcurrentHashMap 原理 |
| COLLECTION.SET | HashSet / TreeSet |
| COLLECTION.ITERATOR | 迭代器与 fail-fast |
| COLLECTION.COPY_ON_WRITE | 线程安全集合与 CopyOnWriteArrayList |

## 3. CONCURRENCY — 并发

| code | 知识点 |
|---|---|
| CONCURRENCY.THREAD_LIFECYCLE | 线程生命周期与状态 |
| CONCURRENCY.SYNCHRONIZED | synchronized 与锁升级 |
| CONCURRENCY.VOLATILE | volatile 与内存可见性 |
| CONCURRENCY.CAS | CAS 与原子类 |
| CONCURRENCY.AQS | AQS 原理 |
| CONCURRENCY.LOCK | ReentrantLock 与 Condition |
| CONCURRENCY.THREAD_POOL | 线程池原理与参数 |
| CONCURRENCY.THREADLOCAL | ThreadLocal 与内存泄漏 |
| CONCURRENCY.DEADLOCK | 死锁与排查 |
| CONCURRENCY.TOOLS | CountDownLatch / Semaphore / CyclicBarrier |

## 4. JVM

| code | 知识点 |
|---|---|
| JVM.MEMORY | 运行时数据区与内存区域 |
| JVM.CLASSLOADER | 类加载机制与双亲委派 |
| JVM.GC_ALGORITHM | 垃圾回收算法 |
| JVM.GC_COLLECTORS | 常见垃圾收集器（CMS/G1/ZGC） |
| JVM.OOM | OOM 排查与 JVM 参数 |
| JVM.JMM | Java 内存模型 |
| JVM.BYTECODE | 字节码与类文件结构 |
| JVM.JIT | JIT 编译与逃逸分析 |

## 5. SPRING

| code | 知识点 |
|---|---|
| SPRING.IOC | IoC 与依赖注入 |
| SPRING.BEAN_LIFECYCLE | Bean 生命周期 |
| SPRING.AOP | AOP 与动态代理 |
| SPRING.TRANSACTION | 事务原理与失效场景 |
| SPRING.CIRCULAR_DEPENDENCY | 循环依赖与三级缓存 |
| SPRING.MVC | Spring MVC 请求处理流程 |
| SPRING.AUTO_CONFIG | Spring Boot 自动装配 |
| SPRING.PATTERNS | 设计模式在 Spring 中的应用 |

## 6. MYSQL

| code | 知识点 |
|---|---|
| MYSQL.INDEX_STRUCTURE | 索引数据结构（B+ 树） |
| MYSQL.INDEX_TYPES | 聚簇索引与二级索引 |
| MYSQL.TRANSACTION | 事务与隔离级别 |
| MYSQL.MVCC | MVCC 原理 |
| MYSQL.LOCK | 锁机制（行锁/间隙锁/意向锁） |
| MYSQL.SQL_OPTIMIZATION | SQL 优化与执行计划 |
| MYSQL.LOG | redo / undo / binlog |
| MYSQL.REPLICATION | 主从复制与高可用 |
| MYSQL.SHARDING | 分库分表 |

## 7. REDIS

| code | 知识点 |
|---|---|
| REDIS.DATA_TYPES | 基本数据结构与使用场景 |
| REDIS.PERSISTENCE | 持久化 RDB / AOF |
| REDIS.CACHE_PROBLEMS | 缓存穿透 / 击穿 / 雪崩 |
| REDIS.CONSISTENCY | 缓存一致性方案 |
| REDIS.DISTRIBUTED_LOCK | 分布式锁 |
| REDIS.EVICTION | 过期策略与内存淘汰 |
| REDIS.CLUSTER | 集群与主从 |
| REDIS.INTERNAL | 底层数据结构（SDS/跳表/压缩列表） |

## 8. MQ — 消息队列

| code | 知识点 |
|---|---|
| MQ.ROLE | 消息队列作用与选型 |
| MQ.KAFKA | Kafka 架构与高吞吐 |
| MQ.RELIABILITY | 消息可靠性（不丢/不重） |
| MQ.ORDER | 顺序消息 |
| MQ.IDEMPOTENT | 重复消费与幂等 |
| MQ.BACKLOG | 消息堆积处理 |
| MQ.COMPARE | 主流 MQ 对比 |

## 9. DISTRIBUTED — 分布式

| code | 知识点 |
|---|---|
| DISTRIBUTED.CAP | CAP 与 BASE 理论 |
| DISTRIBUTED.TRANSACTION | 分布式事务（2PC/TCC/Saga/本地消息表） |
| DISTRIBUTED.ID | 分布式 ID 生成 |
| DISTRIBUTED.LOCK | 分布式锁实现与对比 |
| DISTRIBUTED.REGISTRY | 服务注册与发现 |
| DISTRIBUTED.LOAD_BALANCE | 负载均衡算法 |
| DISTRIBUTED.RESILIENCE | 限流 / 熔断 / 降级 |
| DISTRIBUTED.RPC | RPC 原理 |

## 10. NETWORK — 计算机网络

| code | 知识点 |
|---|---|
| NETWORK.MODEL | OSI 与 TCP/IP 模型 |
| NETWORK.TCP | TCP 三次握手四次挥手 |
| NETWORK.RELIABILITY | TCP 可靠性（重传/滑动窗口/拥塞控制） |
| NETWORK.HTTP | HTTP 与 HTTPS |
| NETWORK.HTTP_VERSIONS | HTTP/1.1 vs HTTP/2 vs HTTP/3 |
| NETWORK.AUTH | Cookie / Session / Token |
| NETWORK.DNS | DNS 解析过程 |
| NETWORK.SECURITY | 常见 Web 攻击（XSS/CSRF） |

## 11. OS — 操作系统

| code | 知识点 |
|---|---|
| OS.PROCESS_THREAD | 进程与线程 |
| OS.IPC | 进程间通信 |
| OS.DEADLOCK | 死锁与银行家算法 |
| OS.VIRTUAL_MEMORY | 虚拟内存与分页 |
| OS.PAGE_REPLACEMENT | 页面置换算法 |
| OS.IO_MODEL | IO 模型（BIO/NIO/AIO/多路复用） |
| OS.SYSCALL | 用户态内核态与系统调用 |
| OS.FILESYSTEM | 文件系统 |

## 12. DESIGN — 设计模式与系统设计

| code | 知识点 |
|---|---|
| DESIGN.SINGLETON | 单例模式 |
| DESIGN.FACTORY | 工厂与抽象工厂 |
| DESIGN.STRATEGY | 策略模式 |
| DESIGN.OBSERVER | 观察者模式 |
| DESIGN.TEMPLATE | 模板方法模式 |
| DESIGN.PROXY | 代理模式 |
| DESIGN.CHAIN | 责任链模式 |
| DESIGN.SYSTEM_DESIGN | 系统设计方法论（高并发/高可用/可扩展） |

---

## 审核要点（请确认）

1. **模块范围**：12 个模块是否够全？要不要加「微服务 / 云原生 / Linux 命令」等？
2. **知识点粒度**：每个知识点拆分是否合适（不能太粗也不能太细，要能被 1~3 道题考察）？
3. **缺失项**：有没有你认为必考但这里漏掉的点？
4. **code 命名**：是否接受 `模块CODE.知识点CODE` 点分规则？
