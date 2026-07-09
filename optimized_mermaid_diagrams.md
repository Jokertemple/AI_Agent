# 优化后的Mermaid图表集合
# 针对"小彩"语音助手系统的10个核心逻辑结构图

## 图2-1 技术架构图（优化版）
## 设计思路：采用四层架构横向展开，使用subgraph分组，避免垂直瘦长

```mermaid
graph TB
    subgraph Presentation["📱 悬浮窗展示层"]
        direction LR
        A1[主应用界面<br/>MainActivity]
        A2[悬浮窗界面<br/>FloatingWindowService]
        A3[UI组件库<br/>Jetpack Compose]
    end
    
    subgraph Interaction["🎤 语音交互层"]
        direction LR
        B1[语音识别ASR<br/>DualSpeechRecognizer]
        B2[语音合成TTS<br/>DualTTSManager]
        B3[音频采集与播放<br/>AudioRecorder/Player]
    end
    
    subgraph Business["⚙️ 业务逻辑层"]
        direction LR
        C1[意图识别引擎<br/>AppIntentHelper/NLUEngine]
        C2[对话管理器<br/>AIEngine]
        C3[动作执行器<br/>ActionExecutor]
        C4[在线对话引擎<br/>ChatEngine]
    end
    
    subgraph Data["💾 数据持久层"]
        direction LR
        D1[(Room数据库)]
        D2[SharedPreferences]
        D3[文件存储<br/>模型资源]
    end
    
    Presentation --> Interaction
    Interaction --> Business
    Business --> Data
    
    C2 -.->|JNI桥接| E[本地LLM推理引擎<br/>LLMEngine/MNN]
    C4 -.->|HTTP| F[云端大语言模型<br/>通义千问API]
    
    style Presentation fill:#e1f5fe,stroke:#01579b,stroke-width:2px
    style Interaction fill:#fff3e0,stroke:#e65100,stroke-width:2px
    style Business fill:#f3e5f5,stroke:#4a148c,stroke-width:2px
    style Data fill:#e8f5e9,stroke:#1b5e20,stroke-width:2px
    style E fill:#fce4ec,stroke:#880e4f,stroke-width:2px
    style F fill:#fff9c4,stroke:#f57f17,stroke-width:2px
```

---

## 图3-1 悬浮按钮触摸事件处理流程（优化版）
## 设计思路：采用状态机模式，左右分支对称分布，中心决策节点

```mermaid
stateDiagram-v2
    [*] --> Idle: 初始化
    
    Idle --> TouchDown: ACTION_DOWN<br/>记录初始位置
    
    TouchDown --> TouchMove: 移动距离 > 10px<br/>进入拖拽模式
    TouchDown --> TouchUp: 手指抬起<br/>距离 ≤ 10px
    
    TouchMove --> Dragging: 按钮跟随手指移动
    Dragging --> ShowDeleteZone: 距离底部 < 150px<br/>显示删除区域
    Dragging --> TouchUp: 手指抬起
    
    ShowDeleteZone --> DeleteService: 继续拖入删除区
    ShowDeleteZone --> TouchUp: 手指抬起离开删除区
    
    TouchUp --> ExpandWindow: 当前状态 = 拖拽前<br/>触发点击事件
    TouchUp --> EndDrag: 当前状态 = 拖拽中<br/>结束拖拽
    
    DeleteService --> [*]: 关闭悬浮窗服务
    ExpandWindow --> [*]: 展开聊天窗口
    EndDrag --> [*]: 保持当前位置
    
    note right of TouchDown
        使用rawX/rawY绝对坐标
        避免累积误差
    end note
    
    note left of ShowDeleteZone
        显示半透明红色区域
        提供视觉反馈
    end note
```

---

## 图3-2 双引擎架构图（优化版）
## 设计思路：采用对称式架构，中间为统一接口，两侧为在线/离线引擎

```mermaid
graph LR
    subgraph UserInterface["🎯 统一接口层"]
        direction TB
        UI1[DualSpeechRecognizer<br/>统一语音识别接口]
        UI2[DualTTSManager<br/>统一语音合成接口]
    end
    
    subgraph Decision["🔀 引擎选择决策层"]
        direction TB
        D1{NetworkMonitor<br/>网络状态检测}
        D2[UnifiedSpeechRecognizer<br/>引擎实例化工厂]
        D3[引擎降级容错机制]
    end
    
    subgraph OnlineEngine["☁️ 在线引擎（高性能）"]
        direction TB
        O1[讯飞SparkChain SDK<br/>云端ASR服务]
        O2[讯飞TTS SDK<br/>云端合成服务]
    end
    
    subgraph OfflineEngine["📱 离线引擎（高可用）"]
        direction TB
        OF1[Android SpeechRecognizer<br/>系统本地识别]
        OF2[Android TextToSpeech<br/>系统本地合成]
    end
    
    UserInterface --> Decision
    Decision -->|网络正常| OnlineEngine
    Decision -->|网络断开/异常| OfflineEngine
    OnlineEngine -.->|降级| OfflineEngine
    
    style UserInterface fill:#e3f2fd,stroke:#1565c0,stroke-width:3px
    style Decision fill:#fff8e1,stroke:#f57f17,stroke-width:3px
    style OnlineEngine fill:#e8f5e9,stroke:#2e7d32,stroke-width:3px
    style OfflineEngine fill:#fce4ec,stroke:#c62828,stroke-width:3px
```

---

## 图3-3 语音识别引擎选择与执行流程（优化版）
## 设计思路：采用流程图+子图结合，突出决策分支的并行性

```mermaid
flowchart TD
    Start([开始]) --> Init[调用startListening方法]
    
    Init --> CheckNetwork{查询NetworkMonitor<br/>获取网络状态}
    
    CheckNetwork -->|网络连接正常| CreateOnline[实例化SparkChainRecognizer<br/>在线引擎]
    CheckNetwork -->|网络断开| CreateOffline[实例化SystemSpeechRecognizer<br/>离线引擎]
    
    CreateOnline --> StartRecognition[启动语音识别]
    CreateOffline --> StartRecognition
    
    StartRecognition --> ProcessResult{等待识别结果回调}
    
    ProcessResult -->|成功返回| ParseResult[解析识别文本]
    ProcessResult -->|错误/超时| HandleError[错误处理与重试机制]
    
    ParseResult --> Callback[通过回调函数返回结果]
    HandleError -->|可重试| StartRecognition
    HandleError -->|不可恢复| ErrorReturn[返回错误信息]
    
    Callback --> End([结束])
    ErrorReturn --> End
    
    subgraph Sub_Online["在线引擎路径"]
        CreateOnline
        StartRecognition
    end
    
    subgraph Sub_Offline["离线引擎路径"]
        CreateOffline
        StartRecognition
    end
    
    style Start fill:#4caf50,color:#fff
    style End fill:#f44336,color:#fff
    style CheckNetwork fill:#ff9800,color:#fff
    style Sub_Online fill:#e3f2fd,stroke:#1565c0
    style Sub_Offline fill:#fce4ec,stroke:#c62828
```

---

## 图3-4 TTS引擎选择与降级策略（优化版）
## 设计思路：突出三层降级保障，采用嵌套决策结构

```mermaid
flowchart TD
    Start([开始TTS合成请求]) --> Layer1{第一层：网络检查<br/>networkMonitor.status}
    
    Layer1 -->|网络正常且<br/>讯飞引擎已初始化| SelectXunfei[选择讯飞TTS引擎]
    Layer1 -->|网络断开或<br/>引擎未就绪| Fallback1[❌ 降级到系统TTS]
    
    SelectXunfei --> Layer2{第二层：空指针检查<br/>xunfeiSynthesizer != null}
    
    Layer2 -->|非空| ExecuteXunfei[调用讯飞synthesizer.speak]
    Layer2 -->|为空| Fallback2[❌ 降级到系统TTS]
    
    ExecuteXunfei --> Layer3{第三层：异常捕获<br/>try-catch包围}
    
    Layer3 -->|执行成功| Success([✅ 成功播放语音])
    Layer3 -->|抛出异常| Fallback3[❌ 降级到系统TTS]
    
    Fallback1 --> ExecuteSystem[调用系统TTS引擎<br/>TextToSpeech.speak]
    Fallback2 --> ExecuteSystem
    Fallback3 --> ExecuteSystem
    
    ExecuteSystem --> FinalSuccess([✅ 系统TTS播放成功])
    
    subgraph Degradation["三层降级保障机制"]
        direction TB
        L1[第一层：网络状态预检]
        L2[第二层：运行时空指针检查]
        L3[第三层：全局异常捕获兜底]
        L1 --> L2 --> L3
    end
    
    style Start fill:#2196f3,color:#fff
    style Success fill:#4caf50,color:#fff
    style FinalSuccess fill:#4caf50,color:#fff
    style Degradation fill:#fff3e0,stroke:#ff6f00,stroke-dasharray: 5 5
    style Layer1 fill:#ff9800,color:#fff
    style Layer2 fill:#ff9800,color:#fff
    style Layer3 fill:#ff9800,color:#fff
```

---

## 图3-5 多层次意图识别的整体流程（优化版）
## 设计思路：采用瀑布流+并行分支，每层独立成组

```mermaid
flowchart TD
    Input([用户输入文本]) --> L1[L1: AppIntentHelper<br/>应用操作意图识别]
    
    L1 --> L1_Check{是否匹配<br/>打开/关闭应用?}
    
    L1_Check -->|✅ 匹配成功| Return1[返回OPEN_APP/CLOSE_APP意图<br/>置信度: 0.7-0.95]
    L1_Check -->|❌ 未匹配| L2[L2: NLUEngine<br/>系统指令意图识别]
    
    L2 --> L2_Check{关键词匹配+<br/>槽位提取}
    
    L2_Check -->|✅ 高置信度≥0.7| Return2[返回系统指令意图<br/>音量/时间/搜索等]
    L2_Check -->|❌ 低置信度<0.7| L3[L3: 在线LLM深度理解<br/>调用云端大模型]
    
    L3 --> L3_Check{语义分析结果}
    
    L3_Check -->|✅ 识别出明确意图| Return3[返回复杂语义意图<br/>置信度: 0.6-0.9]
    L3_Check -->|❌ 无法识别| L4[L4: 闲聊兜底模式<br/>ChatEngine处理]
    
    L4 --> Return4[进入通用对话模式<br/>保持上下文连贯性]
    
    Return1 --> Output([输出最终意图])
    Return2 --> Output
    Return3 --> Output
    Return4 --> Output
    
    subgraph Layer1["第一层：轻量级规则匹配"]
        L1
        L1_Check
    end
    
    subgraph Layer2["第二层：NLU模板匹配"]
        L2
        L2_Check
    end
    
    subgraph Layer3["第三层：在线深度理解"]
        L3
        L3_Check
    end
    
    subgraph Layer4["第四层：闲聊兜底"]
        L4
    end
    
    style Input fill:#9c27b0,color:#fff
    style Output fill:#9c27b0,color:#fff
    style Layer1 fill:#e8f5e9,stroke:#2e7d32
    style Layer2 fill:#e3f2fd,stroke:#1565c0
    style Layer3 fill:#fff3e0,stroke:#ef6c00
    style Layer4 fill:#fce4ec,stroke:#c62828
```

---

## 图3-6 置信度逻辑计算规则（优化版）
## 设计思路：采用决策树形式，紧凑布局，适合简单逻辑

```mermaid
flowchart TD
    Start([开始置信度计算]) --> CheckSlots{所有必需槽位<br/>是否提取完整?}
    
    CheckSlots -->|是| CheckKeywords{命中关键词数量<br/>matchCount}
    
    CheckKeywords -->|≥2个| HighConf[返回高置信度<br/>confidence = 0.9<br/>✅ 高度可靠匹配]
    
    CheckKeywords -->|=1个| MediumConf[返回中等置信度<br/>confidence = 0.7<br/>⚠️ 较可靠匹配]
    
    CheckSlots -->|否| LowConf[返回低置信度<br/>confidence = 0.5<br/>❌ 一般匹配<br/>可能被高层覆盖]
    
    HighConf --> End([输出最终置信度])
    MediumConf --> End
    LowConf --> End
    
    subgraph Rule["启发式规则说明"]
        direction LR
        R1[📌 必需槽位完整性<br/>优先级最高]
        R2[📌 关键词命中数量<br/>作为辅助判断]
        R3[📌 置信度阈值<br/>决定是否继续上层分析]
    end
    
    style Start fill:#673ab7,color:#fff
    style End fill:#673ab7,color:#fff
    style HighConf fill:#4caf50,color:#fff
    style MediumConf fill:#ff9800,color:#fff
    style LowConf fill:#f44336,color:#fff
    style Rule fill:#f3e5f5,stroke:#7b1fa2,stroke-dasharray: 5 5
```

---

## 图3-7 JNI桥接架构（优化版）
## 设计思路：采用三明治架构，清晰展示跨层调用关系

```mermaid
graph TB
    subgraph KotlinLayer["📱 Kotlin应用层"]
        direction LR
        K1[AIEngine<br/>智能调度引擎]
        K2[LLMEngine<br/>JNI桥接类]
        K3[external fun 声明<br/>原生方法签名]
    end
    
    subgraph JNILayer["🔗 JNI桥接层"]
        direction LR
        J1[JNI函数查找机制<br/>动态链接]
        J2[C++ JNI函数<br/>Java_com_xiaocai_LLMEngine_xxx]
        J3[数据类型转换<br/>jstring ↔ std::string]
    end
    
    subgraph CPPLayer["⚙️ C++原生层"]
        direction LR
        C1[MNN推理引擎<br/>模型加载与执行]
        C2[llm_jni.so<br/>原生共享库]
        C3[c++_shared.so<br/>C++运行时依赖]
    end
    
    K1 -->|调用| K2
    K2 -->|声明| K3
    K3 ==>|JVM自动映射| J2
    J2 --> J1
    J1 --> J3
    J3 ==>|调用原生实现| C1
    C1 --> C2
    C2 --> C3
    
    KotlinLayer ~~~ JNILayer
    JNILayer ~~~ CPPLayer
    
    style KotlinLayer fill:#e3f2fd,stroke:#0d47a1,stroke-width:3px
    style JNILayer fill:#fff8e1,stroke:#ff6f00,stroke-width:3px
    style CPPLayer fill:#fce4ec,stroke:#880e4f,stroke-width:3px
    
    K2 fill:#bbdefb,stroke:#1565c0
    J2 fill:#ffecb3,stroke:#ef6c00
    C1 fill:#ffcdd2,stroke:#c62828
```

---

## 图3-8 AIEngine指令处理完整流程（优化版）
## 设计思路：采用三层递进+快速路径高亮，复杂但清晰

```mermaid
flowchart TD
    Start([用户输入指令]) --> Preprocess[预处理：<br/>文本清洗/标准化]
    
    Preprocess --> Layer1[L1: 离线快速匹配<br/>AppIntentHelper + NLUEngine]
    
    Layer1 --> L1_Success{离线匹配成功?<br/>confidence ≥ 0.5}
    
    L1_Success -->|✅ 是| QuickPath[⚡ 快速路径<br/>响应延迟 <100ms]
    L1_Success -->|❌ 否| Layer2[L2: 在线LLM深度分析<br/>调用云端大模型API]
    
    QuickPath --> Execute1[ActionExecutor<br/>执行系统操作]
    
    Layer2 --> L2_Check{网络正常?<br/>API可用?}
    
    L2_Check -->|✅ 正常| CallLLM[发送至云端LLM<br/>等待推理结果]
    L2_Check -->|❌ 异常| Layer3[L3: 闲聊兜底模式]
    
    CallLLM --> ParseResponse[解析LLM响应<br/>提取意图与参数]
    ParseResponse --> Execute2[ActionExecutor<br/>执行复杂操作]
    
    Layer3 --> ChatMode[ChatEngine接管<br/>通用对话处理]
    ChatMode --> GenerateReply[生成自然语言回复]
    
    Execute1 --> TTS[TTS语音合成<br/>DualTTSManager]
    Execute2 --> TTS
    GenerateReply --> TTS
    
    TTS --> PlayAudio[播放语音响应]
    PlayAudio --> SaveHistory[保存对话历史<br/>Room数据库]
    SaveHistory --> End([完成 ✓])
    
    subgraph FastTrack["⚡ 快速路径（离线匹配）"]
        Layer1
        L1_Success
        QuickPath
        Execute1
    end
    
    subgraph DeepAnalysis["🧠 深度路径（在线分析）"]
        Layer2
        L2_Check
        CallLLM
        ParseResponse
        Execute2
    end
    
    subgraph Fallback["💬 兜底路径（闲聊模式）"]
        Layer3
        ChatMode
        GenerateReply
    end
    
    style Start fill:#2196f3,color:#fff
    style End fill:#4caf50,color:#fff
    style FastTrack fill:#e8f5e9,stroke:#2e7d32,stroke-dasharray: 5 5
    style DeepAnalysis fill:#e3f2fd,stroke:#1565c0,stroke-dasharray: 5 5
    style Fallback fill:#fff3e0,stroke:#ef6c00,stroke-dasharray: 5 5
    style QuickPath fill:#c8e6c9,stroke:#388e3c,stroke-width:2px
```

---

## 图3-9 openApp三级查找策略（优化版）
## 设计思路：采用漏斗模型，逐级放宽条件，视觉上呈现收敛效果

```mermaid
flowchart LR
    Input(["用户说：'打开微信'"]) --> Level1[L1: 精确匹配<br/>最严格]
    
    Level1 --> Check1{appName == <br/>"微信"?<br/>完全相等}
    
    Check1 -->|✅ 命中| Success1[✅ 直接启动<br/>com.tencent.mm]
    Check1 -->|❌ 未命中| Level2[L2: 包含匹配<br/>允许简称]
    
    Level2 --> Check2{input.contains<br/>(appName)?<br/>包容关系}
    
    Check2 -->|✅ 命中| Success2[✅ 启动应用<br/>容忍"打开wx"等简称]
    Check2 -->|❌ 未命中| Level3[L3: 包名直查<br/>最后兜底]
    
    Level3 --> Check3{isValidPackageName?<br/>技术用户直接说包名}
    
    Check3 -->|✅ 合法包名| Success3[✅ 尝试启动<br/>指定包名应用]
    Check3 -->|❌ 无效| Fail[❌ 应用未找到<br/>提示用户重新表达]
    
    Success1 --> End([完成])
    Success2 --> End
    Success3 --> End
    Fail --> End
    
    subgraph Strategy["三级渐进式查找策略"]
        direction TB
        S1[🎯 第一级：精确匹配<br/>误匹配率最低]
        S2[🎯 第二级：模糊匹配<br/>用户体验最优]
        S3[🎯 第三级：兜底匹配<br/>覆盖边缘场景]
        S1 --> S2 --> S3
    end
    
    style Input fill:#9c27b0,color:#fff
    style End fill:#9c27b0,color:#fff
    style Level1 fill:#e8f5e9,stroke:#2e7d32
    style Level2 fill:#fff3e0,stroke:#ef6c00
    style Level3 fill:#fce4ec,stroke:#c62828
    style Strategy fill:#f3e5f5,stroke:#7b1fa2,stroke-dasharray: 5 5
    style Success1 fill:#c8e6c9
    style Success2 fill:#ffe0b2
    style Success3 fill:#ffcdd2
```

---

## 总结：优化要点说明

### 🎨 样式多样化：
1. **图2-1**: 四层横向架构图 + subgraph分组
2. **图3-1**: 状态机图（stateDiagram-v2）替代传统流程图
3. **图3-2**: 左右对称架构图（LR方向）
4. **图3-3**: 流程图 + 双路径子图对比
5. **图3-4**: 嵌套决策 + 三层降级子图强调
6. **图3-5**: 瀑布流 + 四层独立着色分组
7. **图3-6**: 紧凑决策树 + 规则说明框
8. **图3-7**: 三明治跨层架构图（TB方向）
9. **图3-8**: 复杂流程 + 三路径彩色分区
10. **图3-9**: 漏斗模型（LR方向）+ 收敛视觉效果

### ✨ 布局优化：
- **避免单一垂直长条**：混用TD/LR方向
- **使用subgraph分组**：让相关模块聚集
- **添加颜色填充**：区分功能域，视觉丰富
- **合理使用形状**：圆角矩形、菱形、圆柱体等
- **控制节点密度**：避免过稀疏导致空洞感
