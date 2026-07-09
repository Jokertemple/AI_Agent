from docx import Document
import re

doc = Document(r'c:\Users\123\Desktop\AI_agent\本科毕设.docx')

print("=== 论文结构分析 ===\n")

for i, para in enumerate(doc.paragraphs):
    text = para.text.strip()
    if text:
        # 检查是否是标题（通过样式或格式判断）
        if para.style.name.startswith('Heading'):
            print(f"[{para.style.name}] {text}")
        elif len(text) < 100 and (text.startswith('第') or text.startswith('1.') or text.startswith('2.') or
                                  text.startswith('3.') or text.startswith('4.') or text.startswith('5.') or
                                  '章' in text or '节' in text or '摘要' in text or '封面' in text):
            print(f"[可能标题] {text}")
        elif i < 50:  # 打印前50个非空段落
            print(f"{i}: {text[:100]}...")
