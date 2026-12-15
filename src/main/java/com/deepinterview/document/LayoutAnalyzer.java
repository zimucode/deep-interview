package com.deepinterview.document;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Component;

/**
 * 版面分析：按页把视觉行整理成栏，并给出正确的阅读顺序。
 *
 * <p>三条规则：
 * <ol>
 *   <li><b>先按页码</b>：PDF 每页的 y 坐标都会重新开始，不能把所有页混在一起按 y 排序；</li>
 *   <li><b>按横坐标聚类分栏</b>：只有「内容量足够」的簇才是真的一栏。右对齐的日期、
 *       居中的姓名/联系方式这类短文本簇不是栏，仍然留在同一栏里按行读取；</li>
 *   <li><b>同一行合并</b>：同一栏里 y 相同的多个片段（如「学校 + 日期」）合并成一个视觉行。</li>
 * </ol>
 */
@Component
public class LayoutAnalyzer {

    /** 行起始横坐标的聚类间隔阈值占页宽的比例。 */
    private static final float COLUMN_GAP_RATIO = 0.06f;

    /** 一个簇要被当成独立一栏，至少占本页文字量的比例。 */
    private static final float MIN_COLUMN_CHAR_SHARE = 0.10f;

    /** 判断同一行的 y 容差。 */
    private static final float SAME_LINE_TOLERANCE = 3f;

    /** 项目符号前缀（含常见的 Wingdings 私用区符号）。 */
    private static final String BULLET_PREFIXES = "•·▪◦●○■□–—*-?\uF0B7\uF0D8\uF0A7";

    /**
     * 分析版面。
     */
    public LayoutAnalysis analyze(List<DocumentBlock> lines) {
        List<DocumentBlock> nonBlank = lines.stream()
                .filter(block -> !block.isBlank())
                .toList();
        if (nonBlank.isEmpty()) {
            return new LayoutAnalysis(List.of(), List.of(), "", 1);
        }

        float bodyFontSize = medianFontSize(nonBlank);
        List<DocumentBlock> typed = nonBlank.stream()
                .map(block -> withRefinedKind(block, bodyFontSize))
                .toList();

        Map<Integer, List<DocumentBlock>> byPage = new TreeMap<>();
        for (DocumentBlock block : typed) {
            byPage.computeIfAbsent(block.page(), key -> new ArrayList<>()).add(block);
        }

        List<List<DocumentBlock>> columns = new ArrayList<>();
        List<DocumentBlock> ordered = new ArrayList<>();
        int maxColumns = 1;
        for (List<DocumentBlock> pageBlocks : byPage.values()) {
            List<List<DocumentBlock>> pageColumns = detectColumns(pageBlocks);
            maxColumns = Math.max(maxColumns, pageColumns.size());
            for (List<DocumentBlock> column : pageColumns) {
                List<DocumentBlock> merged = mergeSameLine(column);
                columns.add(merged);
                ordered.addAll(merged);
            }
        }
        String plainText = ordered.stream()
                .map(DocumentBlock::text)
                .reduce((a, b) -> a + "\n" + b)
                .orElse("");
        return new LayoutAnalysis(columns, ordered, plainText, maxColumns);
    }

    /**
     * 对一页内的行按横坐标聚类识别栏。
     */
    private List<List<DocumentBlock>> detectColumns(List<DocumentBlock> lines) {
        // 注意：本机 JDK 的 Stream 没有 mapToFloat，统一用 mapToDouble 再取值。
        float maxX = (float) lines.stream().mapToDouble(block -> block.x()).max().orElse(0d);
        float minX = (float) lines.stream().mapToDouble(block -> block.x()).min().orElse(0d);
        float pageWidth = Math.max(maxX - minX, 1f);
        float threshold = Math.max(pageWidth * COLUMN_GAP_RATIO, 18f);

        List<DocumentBlock> sorted = lines.stream()
                .sorted(Comparator.comparingDouble(DocumentBlock::x))
                .toList();
        List<List<DocumentBlock>> clusters = new ArrayList<>();
        List<DocumentBlock> current = new ArrayList<>();
        float previousX = Float.NaN;
        for (DocumentBlock block : sorted) {
            if (!current.isEmpty() && block.x() - previousX > threshold) {
                clusters.add(current);
                current = new ArrayList<>();
            }
            current.add(block);
            previousX = block.x();
        }
        if (!current.isEmpty()) {
            clusters.add(current);
        }

        int totalChars = lines.stream().mapToInt(block -> block.text().length()).sum();
        int minimumChars = Math.max(20, Math.round(totalChars * MIN_COLUMN_CHAR_SHARE));
        float pageMinY = (float) lines.stream().mapToDouble(block -> block.y()).min().orElse(0d);
        float pageMaxY = (float) lines.stream().mapToDouble(block -> block.y()).max().orElse(0d);
        float pageSpan = Math.max(pageMaxY - pageMinY, 1f);
        List<List<DocumentBlock>> meaningful = clusters.stream()
                .filter(cluster -> cluster.size() >= 2 && charCount(cluster) >= minimumChars
                        // 真正的栏会沿着页面纵向铺开；居中的姓名/联系方式只占顶部几行，不能算一栏
                        && verticalSpan(cluster) >= pageSpan * 0.2f)
                .toList();

        if (meaningful.size() < 2) {
            // 单栏：全部行按 y 排序，不丢弃任何片段（姓名、联系方式、右对齐日期都在这里）。
            return List.of(orderByReading(lines));
        }

        List<List<DocumentBlock>> realColumns = new ArrayList<>(meaningful.stream()
                .sorted(Comparator.comparingDouble(LayoutAnalyzer::minX))
                .limit(2)
                .toList());
        List<DocumentBlock> leftovers = new ArrayList<>();
        for (List<DocumentBlock> cluster : clusters) {
            if (!realColumns.contains(cluster)) {
                leftovers.addAll(cluster);
            }
        }
        for (DocumentBlock block : leftovers) {
            realColumns.get(nearestColumn(block, realColumns)).add(block);
        }

        List<List<DocumentBlock>> result = new ArrayList<>();
        for (List<DocumentBlock> column : realColumns) {
            result.add(orderByReading(column));
        }
        result.sort(Comparator.comparingDouble(LayoutAnalyzer::minX));
        return result;
    }

    private int nearestColumn(DocumentBlock block, List<List<DocumentBlock>> columns) {
        int best = 0;
        float bestDistance = Float.MAX_VALUE;
        for (int i = 0; i < columns.size(); i++) {
            float center = (minX(columns.get(i)) + maxX(columns.get(i))) / 2f;
            float distance = Math.abs(block.x() - center);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return best;
    }

    private static int charCount(List<DocumentBlock> blocks) {
        return blocks.stream().mapToInt(block -> block.text().length()).sum();
    }

    private static float verticalSpan(List<DocumentBlock> blocks) {
        float min = (float) blocks.stream().mapToDouble(block -> block.y()).min().orElse(0d);
        float max = (float) blocks.stream().mapToDouble(block -> block.y()).max().orElse(0d);
        return max - min;
    }

    private static float minX(List<DocumentBlock> blocks) {
        return (float) blocks.stream().mapToDouble(block -> block.x()).min().orElse(0d);
    }

    private static float maxX(List<DocumentBlock> blocks) {
        return (float) blocks.stream().mapToDouble(block -> block.x()).max().orElse(0d);
    }

    /**
     * 同一栏里 y 相同的多个片段（例如「学校」与右对齐的「就读时间」）合并成一个视觉行。
     */
    private List<DocumentBlock> mergeSameLine(List<DocumentBlock> column) {
        List<DocumentBlock> sorted = orderByReading(column);
        List<DocumentBlock> merged = new ArrayList<>();
        List<DocumentBlock> group = new ArrayList<>();
        for (DocumentBlock block : sorted) {
            if (!group.isEmpty() && Math.abs(block.y() - group.get(0).y()) > SAME_LINE_TOLERANCE) {
                merged.add(mergeGroup(group));
                group = new ArrayList<>();
            }
            group.add(block);
        }
        if (!group.isEmpty()) {
            merged.add(mergeGroup(group));
        }
        return merged;
    }

    private DocumentBlock mergeGroup(List<DocumentBlock> group) {
        if (group.size() == 1) {
            return group.get(0);
        }
        StringBuilder text = new StringBuilder();
        for (DocumentBlock block : group) {
            if (text.length() > 0) {
                text.append("  ");
            }
            if (!text.toString().contains(block.text())) {
                text.append(block.text());
            }
        }
        DocumentBlock first = group.get(0);
        float x = minX(group);
        float width = maxX(group) + (float) group.stream().mapToDouble(DocumentBlock::width).max().orElse(0d) - x;
        float fontSize = (float) group.stream().mapToDouble(DocumentBlock::fontSize).max().orElse(0d);
        boolean bold = group.stream().anyMatch(DocumentBlock::bold);
        boolean heading = group.stream().anyMatch(block -> block.kind() == BlockKind.HEADING);
        return new DocumentBlock(text.toString(), heading ? BlockKind.HEADING : first.kind(),
                fontSize, bold, x, first.y(), width, first.indentLevel(), first.page());
    }

    private List<DocumentBlock> orderByReading(List<DocumentBlock> column) {
        return column.stream()
                .sorted(Comparator.comparingInt(DocumentBlock::page)
                        .thenComparingDouble(DocumentBlock::y)
                        .thenComparingDouble(DocumentBlock::x))
                .toList();
    }

    private DocumentBlock withRefinedKind(DocumentBlock block, float bodyFontSize) {
        if (block.kind() == BlockKind.TABLE_ROW) {
            return block;
        }
        String text = block.text();
        if (startsWithBullet(text)) {
            return new DocumentBlock(text, BlockKind.LIST_ITEM, block.fontSize(), block.bold(),
                    block.x(), block.y(), block.width(), block.indentLevel(), block.page());
        }
        if (block.kind() == BlockKind.HEADING || block.looksLikeHeading(bodyFontSize)) {
            return new DocumentBlock(text, BlockKind.HEADING, block.fontSize(), block.bold(),
                    block.x(), block.y(), block.width(), block.indentLevel(), block.page());
        }
        return block;
    }

    private boolean startsWithBullet(String text) {
        if (text.isEmpty()) {
            return false;
        }
        char first = text.charAt(0);
        if (BULLET_PREFIXES.indexOf(first) >= 0 || isBulletLike(first)) {
            return true;
        }
        // 数字或字母编号：1.  1)  (1)  a.  一、
        if (Character.isDigit(first) || Character.isLetter(first)) {
            int index = 0;
            while (index < text.length() && (Character.isDigit(text.charAt(index))
                    || Character.isLetter(text.charAt(index))
                    || text.charAt(index) == ')' || text.charAt(index) == '、')) {
                index++;
            }
            if (index < text.length()) {
                char separator = text.charAt(index);
                if (separator == '.' || separator == ')' || separator == '、' || separator == '）') {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * PDF 里常见的项目符号来自 Wingdings 等字体的私用区字符（如 U+F097），
     * 不能只靠固定的符号列表识别。
     */
    public static boolean isBulletLike(char value) {
        int type = Character.getType(value);
        return type == Character.PRIVATE_USE || type == Character.OTHER_SYMBOL || type == Character.SURROGATE;
    }

    /**
     * 正文字号：按文本长度加权的中位数，避免个别大标题拉高基准。
     */
    float medianFontSize(List<DocumentBlock> lines) {
        List<Float> sizes = new ArrayList<>();
        for (DocumentBlock block : lines) {
            if (block.fontSize() <= 0) {
                continue;
            }
            int repeats = Math.max(1, Math.min(block.text().length(), 200));
            for (int i = 0; i < repeats; i++) {
                sizes.add(block.fontSize());
            }
        }
        if (sizes.isEmpty()) {
            return 0f;
        }
        sizes.sort(Float::compareTo);
        return sizes.get(sizes.size() / 2);
    }
}
