package com.deepinterview.document;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.springframework.stereotype.Component;

/**
 * DOCX 提取：直接利用文档模型里的段落样式、列表与表格结构。
 *
 * <p>Word 简历大量使用表格排版，因此表格行要保留为独立的行块；
 * 「只有第一格有内容」的表格行通常是章节标题，需要单独识别。
 */
@Component
public class DocxTextExtractor implements DocumentTextExtractor {

    @Override
    public SourceType sourceType() {
        return SourceType.DOCX;
    }

    @Override
    public ExtractedDocument extract(byte[] content) {
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(content))) {
            List<DocumentBlock> blocks = new ArrayList<>();
            int order = 0;
            for (IBodyElement element : document.getBodyElements()) {
                if (element instanceof XWPFParagraph paragraph) {
                    DocumentBlock block = fromParagraph(paragraph, order++);
                    if (block != null) {
                        blocks.add(block);
                    }
                } else if (element instanceof XWPFTable table) {
                    blocks.addAll(fromTable(table, order));
                    order += table.getNumberOfRows();
                }
            }
            return ExtractedDocument.of(blocks);
        } catch (IOException e) {
            throw new DocumentExtractionException("DOCX 解析失败，文件可能已损坏", e);
        } catch (RuntimeException e) {
            throw new DocumentExtractionException("DOCX 解析失败，文件可能已损坏", e);
        }
    }

    private DocumentBlock fromParagraph(XWPFParagraph paragraph, int order) {
        String text = paragraph.getText() == null ? "" : paragraph.getText().strip();
        if (text.isEmpty()) {
            return null;
        }
        String styleName = paragraph.getStyle() != null ? paragraph.getStyle() : "";
        BlockKind kind = kindOfStyle(styleName);
        boolean bold = isBold(paragraph);
        float fontSize = fontSizeOf(paragraph);
        int indentLevel = indentLevelOf(paragraph);
        // y 用序号模拟（乘 10 避免被同一行合并的容差误判成同一行）
        return new DocumentBlock(text, kind, fontSize, bold, 0f, order * 10f, 0f, indentLevel);
    }

    private List<DocumentBlock> fromTable(XWPFTable table, int startOrder) {
        List<DocumentBlock> blocks = new ArrayList<>();
        int order = startOrder;
        for (XWPFTableRow row : table.getRows()) {
            List<String> cells = new ArrayList<>();
            for (XWPFTableCell cell : row.getTableCells()) {
                String cellText = cell.getText() == null ? "" : cell.getText().strip();
                cells.add(cellText.replace('\n', ' ').replace('\r', ' ').trim());
            }
            String text = String.join(" | ", cells);
            if (!text.isBlank()) {
                boolean titleRow = nonEmptyCount(cells) == 1 && !cells.get(0).isBlank();
                blocks.add(new DocumentBlock(text,
                        titleRow ? BlockKind.HEADING : BlockKind.TABLE_ROW,
                        0f, false, 0f, order * 10f, 0f, 0));
            }
            order++;
        }
        return blocks;
    }

    private int nonEmptyCount(List<String> cells) {
        int count = 0;
        for (String cell : cells) {
            if (!cell.isBlank()) {
                count++;
            }
        }
        return count;
    }

    private BlockKind kindOfStyle(String styleName) {
        String style = styleName == null ? "" : styleName.toLowerCase(Locale.ROOT);
        if (style.contains("heading") || style.contains("标题") || style.equals("title")) {
            return BlockKind.HEADING;
        }
        if (style.contains("list") || style.contains("列表")) {
            return BlockKind.LIST_ITEM;
        }
        return BlockKind.BODY;
    }

    private boolean isBold(XWPFParagraph paragraph) {
        boolean anyContent = false;
        for (XWPFRun run : paragraph.getRuns()) {
            if (run.text() == null || run.text().isBlank()) {
                continue;
            }
            anyContent = true;
            if (!run.isBold()) {
                return false;
            }
        }
        return anyContent;
    }

    private float fontSizeOf(XWPFParagraph paragraph) {
        for (XWPFRun run : paragraph.getRuns()) {
            int size = run.getFontSize();
            if (size > 0) {
                return size / 2f;
            }
        }
        return 0f;
    }

    /**
     * 缩进层级：Word 的缩进以缇（twip）为单位，一级缩进约 240 缇。
     */
    private int indentLevelOf(XWPFParagraph paragraph) {
        Integer indent = paragraph.getIndentationLeft();
        if (indent == null || indent <= 0) {
            return 0;
        }
        return Math.min(3, (int) Math.round(indent / 240f));
    }
}
