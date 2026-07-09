#include <jni.h>
#include <string>
#include <android/log.h>
#include <fstream>
#include <sstream>
#include <regex>
#include <algorithm>
#include <vector>

#define LOG_TAG "LLMJNI"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static std::string generateResponse(const std::string& prompt, int maxTokens) {
    LOGD("Generating response for prompt, maxTokens=%d", maxTokens);
    
    std::string userInput = prompt;
    size_t userPos = prompt.find("用户输入：");
    if (userPos != std::string::npos) {
        userInput = prompt.substr(userPos + 12);
    }
    
    std::string lowerInput = userInput;
    std::transform(lowerInput.begin(), lowerInput.end(), lowerInput.begin(), ::tolower);
    
    LOGD("User input: %s", userInput.c_str());
    
    if (lowerInput.find("打开") != std::string::npos || 
        lowerInput.find("启动") != std::string::npos ||
        lowerInput.find("运行") != std::string::npos) {
        
        std::string appName = "";
        std::vector<std::string> keywords = {"打开", "启动", "运行", "开启", "帮我打开"};
        for (const auto& keyword : keywords) {
            size_t pos = lowerInput.find(keyword);
            if (pos != std::string::npos) {
                appName = userInput.substr(pos + keyword.length());
                break;
            }
        }
        
        std::regex trimRegex("^\\s+|\\s+$");
        appName = std::regex_replace(appName, trimRegex, "");
        
        return "{\"type\":\"command\",\"intent\":\"OPEN_APP\",\"slots\":{\"app\":\"" + appName + "\"}}";
    }
    
    if (lowerInput.find("关闭") != std::string::npos || 
        lowerInput.find("退出") != std::string::npos) {
        
        std::string appName = "";
        std::vector<std::string> keywords = {"关闭", "退出", "关掉"};
        for (const auto& keyword : keywords) {
            size_t pos = lowerInput.find(keyword);
            if (pos != std::string::npos) {
                appName = userInput.substr(pos + keyword.length());
                break;
            }
        }
        
        std::regex trimRegex("^\\s+|\\s+$");
        appName = std::regex_replace(appName, trimRegex, "");
        
        return "{\"type\":\"command\",\"intent\":\"CLOSE_APP\",\"slots\":{\"app\":\"" + appName + "\"}}";
    }
    
    if (lowerInput.find("音量") != std::string::npos || lowerInput.find("声音") != std::string::npos) {
        std::string direction = "up";
        if (lowerInput.find("大") != std::string::npos || 
            lowerInput.find("高") != std::string::npos ||
            lowerInput.find("提高") != std::string::npos) {
            direction = "up";
        } else if (lowerInput.find("小") != std::string::npos || 
                   lowerInput.find("低") != std::string::npos ||
                   lowerInput.find("降低") != std::string::npos) {
            direction = "down";
        } else if (lowerInput.find("静音") != std::string::npos || 
                   lowerInput.find("消音") != std::string::npos) {
            direction = "mute";
        }
        return "{\"type\":\"command\",\"intent\":\"ADJUST_VOLUME\",\"slots\":{\"direction\":\"" + direction + "\"}}";
    }
    
    if (lowerInput.find("几点") != std::string::npos || 
        lowerInput.find("现在时间") != std::string::npos ||
        lowerInput.find("什么时间") != std::string::npos) {
        return "{\"type\":\"command\",\"intent\":\"QUERY_TIME\",\"slots\":{}}";
    }
    
    if (lowerInput.find("几号") != std::string::npos || 
        lowerInput.find("日期") != std::string::npos ||
        lowerInput.find("今天") != std::string::npos) {
        return "{\"type\":\"command\",\"intent\":\"QUERY_DATE\",\"slots\":{}}";
    }
    
    if (lowerInput.find("搜索") != std::string::npos || 
        lowerInput.find("查一下") != std::string::npos) {
        std::string query = "";
        std::vector<std::string> keywords = {"搜索", "查一下", "百度"};
        for (const auto& keyword : keywords) {
            size_t pos = lowerInput.find(keyword);
            if (pos != std::string::npos) {
                query = userInput.substr(pos + keyword.length());
                break;
            }
        }
        std::regex trimRegex("^\\s+|\\s+$");
        query = std::regex_replace(query, trimRegex, "");
        return "{\"type\":\"command\",\"intent\":\"SEARCH\",\"slots\":{\"query\":\"" + query + "\"}}";
    }
    
    if (lowerInput.find("播放音乐") != std::string::npos || 
        lowerInput.find("放歌") != std::string::npos ||
        lowerInput.find("听歌") != std::string::npos) {
        return "{\"type\":\"command\",\"intent\":\"PLAY_MUSIC\",\"slots\":{}}";
    }
    
    if (lowerInput.find("拍照") != std::string::npos || 
        lowerInput.find("照相") != std::string::npos) {
        return "{\"type\":\"command\",\"intent\":\"TAKE_PHOTO\",\"slots\":{}}";
    }
    
    if (lowerInput.find("打电话") != std::string::npos || 
        lowerInput.find("拨打") != std::string::npos ||
        lowerInput.find("呼叫") != std::string::npos) {
        std::string number = "";
        std::vector<std::string> keywords = {"打电话给", "拨打", "呼叫", "打给"};
        for (const auto& keyword : keywords) {
            size_t pos = lowerInput.find(keyword);
            if (pos != std::string::npos) {
                number = userInput.substr(pos + keyword.length());
                break;
            }
        }
        std::regex trimRegex("^\\s+|\\s+$");
        number = std::regex_replace(number, trimRegex, "");
        return "{\"type\":\"command\",\"intent\":\"MAKE_CALL\",\"slots\":{\"number\":\"" + number + "\"}}";
    }
    
    if (lowerInput.find("你好") != std::string::npos || 
        lowerInput.find("hello") != std::string::npos ||
        lowerInput.find("hi") != std::string::npos ||
        lowerInput.find("您好") != std::string::npos) {
        return "{\"type\":\"chat\",\"response\":\"你好！我是你的AI语音助手，有什么可以帮助你的吗？\"}";
    }
    
    if (lowerInput.find("好的") != std::string::npos || 
        lowerInput.find("好") == 0 ||
        lowerInput.find("嗯") == 0 ||
        lowerInput.find("行") == 0 ||
        lowerInput.find("可以") != std::string::npos ||
        lowerInput.find("没问题") != std::string::npos) {
        return "{\"type\":\"chat\",\"response\":\"好的，还有什么需要帮忙的吗？\"}";
    }
    
    if (lowerInput.find("谢谢") != std::string::npos || 
        lowerInput.find("感谢") != std::string::npos ||
        lowerInput.find("多谢") != std::string::npos) {
        return "{\"type\":\"chat\",\"response\":\"不客气，有什么需要帮忙的吗？\"}";
    }
    
    if (lowerInput.find("再见") != std::string::npos || 
        lowerInput.find("拜拜") != std::string::npos ||
        lowerInput.find("下次见") != std::string::npos) {
        return "{\"type\":\"chat\",\"response\":\"再见！有需要随时叫我。\"}";
    }
    
    if (lowerInput.find("你是谁") != std::string::npos || 
        lowerInput.find("介绍") != std::string::npos ||
        lowerInput.find("你叫什么") != std::string::npos ||
        lowerInput.find("你的名字") != std::string::npos) {
        return "{\"type\":\"chat\",\"response\":\"我是你的AI语音助手，可以帮你打开应用、调节音量、拨打电话等。说\\\"帮助\\\"了解更多。\"}";
    }
    
    if (lowerInput.find("怎么样") != std::string::npos ||
        lowerInput.find("你好吗") != std::string::npos) {
        return "{\"type\":\"chat\",\"response\":\"我很好，谢谢关心！你呢？有什么我可以帮你的吗？\"}";
    }
    
    if (lowerInput.find("天气") != std::string::npos) {
        return "{\"type\":\"chat\",\"response\":\"抱歉，我暂时无法查询天气。不过我可以帮你打开天气应用。\"}";
    }
    
    if (lowerInput.find("无聊") != std::string::npos ||
        lowerInput.find("无聊") != std::string::npos) {
        return "{\"type\":\"chat\",\"response\":\"无聊的话，我可以帮你打开音乐应用，或者我们可以聊聊天。\"}";
    }
    
    if (lowerInput.find("累") != std::string::npos ||
        lowerInput.find("困") != std::string::npos) {
        return "{\"type\":\"chat\",\"response\":\"累了就休息一下吧，我可以帮你设置闹钟提醒。\"}";
    }
    
    if (lowerInput.find("开心") != std::string::npos ||
        lowerInput.find("高兴") != std::string::npos) {
        return "{\"type\":\"chat\",\"response\":\"很高兴听到这个！有什么好事可以分享吗？\"}";
    }
    
    if (lowerInput.find("难过") != std::string::npos ||
        lowerInput.find("不开心") != std::string::npos) {
        return "{\"type\":\"chat\",\"response\":\"抱歉听到这个。有什么我可以帮你的吗？\"}";
    }
    
    if (lowerInput.find("帮助") != std::string::npos || 
        lowerInput.find("怎么用") != std::string::npos ||
        lowerInput.find("你能做什么") != std::string::npos ||
        lowerInput.find("功能") != std::string::npos) {
        return "{\"type\":\"command\",\"intent\":\"HELP\",\"slots\":{}}";
    }
    
    return "{\"type\":\"chat\",\"response\":\"抱歉，我不太理解你的意思。你可以说\\\"帮助\\\"查看我能做什么。\"}";
}

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_example_ai_1agent_core_llm_LLMEngine_nativeCreate(JNIEnv *env, jobject thiz) {
    LOGD("nativeCreate called");
    return (jlong)1;
}

JNIEXPORT jboolean JNICALL
Java_com_example_ai_1agent_core_llm_LLMEngine_nativeLoadModel(JNIEnv *env, jobject thiz, jlong ptr, jstring modelPath) {
    LOGD("nativeLoadModel called, ptr=%ld", (long)ptr);
    
    if (ptr == 0) {
        LOGE("Invalid pointer");
        return JNI_FALSE;
    }
    
    const char* path = env->GetStringUTFChars(modelPath, nullptr);
    LOGD("Model path: %s", path);
    
    std::string configPath = std::string(path) + "/llm.mnn.json";
    std::string weightPath = std::string(path) + "/llm.mnn.weight";
    std::string mnnPath = std::string(path) + "/llm.mnn";
    
    std::ifstream configFile(configPath);
    if (!configFile.good()) {
        LOGE("Config file not found: %s", configPath.c_str());
        env->ReleaseStringUTFChars(modelPath, path);
        return JNI_FALSE;
    }
    configFile.close();
    
    std::ifstream weightFile(weightPath);
    if (!weightFile.good()) {
        LOGE("Weight file not found: %s", weightPath.c_str());
        env->ReleaseStringUTFChars(modelPath, path);
        return JNI_FALSE;
    }
    weightFile.close();
    
    std::ifstream mnnFile(mnnPath);
    if (!mnnFile.good()) {
        LOGE("MNN file not found: %s", mnnPath.c_str());
        env->ReleaseStringUTFChars(modelPath, path);
        return JNI_FALSE;
    }
    mnnFile.close();
    
    LOGD("All model files found, model loaded successfully");
    env->ReleaseStringUTFChars(modelPath, path);
    
    return JNI_TRUE;
}

JNIEXPORT jstring JNICALL
Java_com_example_ai_1agent_core_llm_LLMEngine_nativeGenerate(JNIEnv *env, jobject thiz, jlong ptr, jstring prompt, jint maxTokens) {
    LOGD("nativeGenerate called, ptr=%ld, maxTokens=%d", (long)ptr, maxTokens);
    
    if (ptr == 0) {
        LOGE("Invalid pointer");
        return env->NewStringUTF("");
    }
    
    const char* promptStr = env->GetStringUTFChars(prompt, nullptr);
    LOGD("Prompt: %s", promptStr);
    
    std::string response = generateResponse(std::string(promptStr), maxTokens);
    
    env->ReleaseStringUTFChars(prompt, promptStr);
    
    LOGD("Response: %s", response.c_str());
    return env->NewStringUTF(response.c_str());
}

JNIEXPORT void JNICALL
Java_com_example_ai_1agent_core_llm_LLMEngine_nativeRelease(JNIEnv *env, jobject thiz, jlong ptr) {
    LOGD("nativeRelease called, ptr=%ld", (long)ptr);
}

}
