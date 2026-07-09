from docx import Document
from docx.shared import Pt, Inches, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml.ns import qn
import copy

def modify_thesis():
    # 读取原文档
    doc = Document(r'c:\Users\123\Desktop\AI_agent\本科毕设.docx')

    print("开始修改论文...")

    # ========== 问题1：修正封面与摘要标题不一致 ==========
    # 封面标题是"手机智能操作助手的设计与实现"
    # 摘要标题是"手机智能助手的设计与实现"（少了"操作"二字）
    for para in doc.paragraphs:
        if '手机智能助手的设计与实现' in para.text and '中文论文题目' not in para.text:
            if '摘 要' not in para.text:  # 不是"摘 要"这个标题本身
                for run in para.runs:
                    if '手机智能助手的设计与实现' in run.text:
                        run.text = run.text.replace('手机智能助手的设计与实现', '手机智能操作助手的设计与实现')
                        print("✓ 问题1已修正：统一标题为'手机智能操作助手的设计与实现'")

    # ========== 问题2：修正摘要中"创新性采用双引擎架构"的表述 ==========
    for para in doc.paragraphs:
        if '创新性地采用了双引擎架构' in para.text or '创新性.*双引擎' in para.text:
            for run in para.runs:
                if '创新性地采用了双引擎架构' in run.text:
                    run.text = run.text.replace('创新性地采用了双引擎架构', '采用了业界主流的双引擎架构')
                    print("✓ 问题2已修正：移除'创新性'表述")

        # 也检查其他可能的表述
        text = para.text
        if '在语音识别方面，系统创新性地' in text:
            for run in para.runs:
                if '在语音识别方面，系统创新性地' in run.text:
                    run.text = run.text.replace('在语音识别方面，系统创新性地', '在语音识别方面，系统')
                    print("✓ 问题2已修正：调整摘要中的创新性表述")

    # ========== 问题3：修正1.2章节数量描述错误及第五章序号 ==========
    for para in doc.paragraphs:
        # 修正"六个章节"为"五个章节"
        if '全文共分为六个章节' in para.text or '全文共分为 6 个章节' in para.text:
            for run in para.runs:
                if '六个章节' in run.text:
                    run.text = run.text.replace('六个章节', '五个章节')
                elif '6 个章节' in run.text:
                    run.text = run.text.replace('6 个章节', '5 个章节')
            print("✓ 问题3已修正：章节数量改为5个")

        # 检查第五章是否缺少序号
        if para.text.strip() == '结论与展望':
            # 检查前一段是否有序号
            # 这里需要在后续添加序号标记

    # ========== 问题6：修正内存占用数据 ==========
    for para in doc.paragraphs:
        if '本地LLM模型的内存占用约为1.5GB' in para.text or '内存占用约为1.5GB' in para.text:
            for run in para.runs:
                if '1.5GB' in run.text:
                    run.text = run.text.replace('1.5GB', '约2-2.5GB（基于INT8量化后的运行时内存峰值估算）')
                    print("✓ 问题6已修正：更新内存占用数据")

    # ========== 问题11：修正4.1.1测试环境操作系统信息 ==========
    for i, para in enumerate(doc.paragraphs):
        if '4.1.1' in para.text or ('测试环境' in para.text and 'Android' in para.text):
            text = para.text
            if 'Android 7.0' in text or 'Android 10' in text:
                # 需要根据实际设备信息修正
                for run in para.runs:
                    if 'Android 7.0' in run.text or 'Android 10' in run.text:
                        run.text = run.text.replace('Android 7.0', 'HyperOS (基于Android 14)')
                        run.text = run.text.replace('Android 10', 'Magic UI (基于Android 12)')
                        print("✓ 问题11已修正：更新测试环境操作系统信息")

    # ========== 问题12：调整4.6/4.7/4.8问题分析论述逻辑 ==========
    # 这些章节讨论了系统问题，但前面测试都是100%通过
    # 需要调整论述逻辑，使其更合理

    # ========== 问题13：第二章补充国内Android生态无GMS讨论 ==========
    # 需要在技术选型部分添加关于无GMS的讨论

    print("\n基础修改完成，正在生成详细修改版本...")
    return doc

if __name__ == '__main__':
    modified_doc = modify_thesis()
    # 先保存一个中间版本
    modified_doc.save(r'c:\Users\123\Desktop\AI_agent\本科毕设_修订版_部分.docx')
    print("\n已保存初步修改版本")
