package com.deepinterview.document;

/**
 * 文本块的语义类型。
 *
 * <p>类型主要由文档自带的格式信息判定（字号、加粗、段落样式、表格位置），
 * 不做业务语义推断——语义归类由章节切分与模型完成。
 */
public enum BlockKind {

    /** 标题行：字号明显更大或整体加粗。 */
    HEADING,

    /** 普通正文。 */
    BODY,

    /** 列表项：以项目符号或编号开头。 */
    LIST_ITEM,

    /** 表格行：来自 Word 表格或排版成表格的简历。 */
    TABLE_ROW
}
