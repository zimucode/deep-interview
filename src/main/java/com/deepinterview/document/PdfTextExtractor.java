package com.deepinterview.document;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.font.PDFontDescriptor;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.springframework.stereotype.Component;

/**
 * PDF 提取：保留每个视觉行的坐标、字号与加粗信息，并按行合并文本片段。
 *
 * <p>关键点是「同一行的左右两栏必须拆开」：双栏简历里「教育背景」和「技能」
 * 往往在同一基线上，如果按 y 聚类直接合并就会交错。这里在行内按横向间距
 * 再次切分，间距明显大于字距时视为另一栏。
 */
@Component
public class PdfTextExtractor implements DocumentTextExtractor {

    /** 同一基线上的纵坐标容差（磅）。 */
    private static final float Y_TOLERANCE = 2.5f;

    /** 行内片段的横向间距阈值，超过则视为另一栏。 */
    private static final float INLINE_GAP_THRESHOLD = 18f;

    @Override
    public SourceType sourceType() {
        return SourceType.PDF;
    }

    @Override
    public ExtractedDocument extract(byte[] content) {
        try (PDDocument document = Loader.loadPDF(content)) {
            List<DocumentBlock> blocks = new ArrayList<>();
            int pageNumber = 1;
            for (PDPage page : document.getPages()) {
                blocks.addAll(extractPage(document, pageNumber));
                pageNumber++;
            }
            return ExtractedDocument.of(blocks);
        } catch (IOException e) {
            throw new DocumentExtractionException("PDF 解析失败，文件可能已损坏", e);
        } catch (RuntimeException e) {
            throw new DocumentExtractionException("PDF 解析失败，文件可能已损坏", e);
        }
    }

    private List<DocumentBlock> extractPage(PDDocument document, int pageNumber) {
        List<Fragment> fragments = new ArrayList<>();
        try {
            CollectingStripper stripper = new CollectingStripper(fragments);
            stripper.setStartPage(pageNumber);
            stripper.setEndPage(pageNumber);
            stripper.getText(document);
        } catch (IOException e) {
            throw new DocumentExtractionException("PDF 解析失败，文件可能已损坏", e);
        }
        return mergeFragments(fragments, pageNumber);
    }

    /**
     * 把文本片段合并成视觉行：先按基线聚类，再在行内按横向间距切分。
     */
    private List<DocumentBlock> mergeFragments(List<Fragment> fragments, int pageNumber) {
        if (fragments.isEmpty()) {
            return List.of();
        }
        // PDFBox 的 YDirAdj 是左上角原点、向下递增，因此 y 越小越靠上。
        List<Fragment> sorted = new ArrayList<>(fragments);
        sorted.sort((a, b) -> {
            int byY = Float.compare(a.y(), b.y());
            return byY != 0 ? byY : Float.compare(a.x(), b.x());
        });

        List<List<Fragment>> bands = new ArrayList<>();
        List<Fragment> band = new ArrayList<>();
        float bandY = 0f;
        for (Fragment fragment : sorted) {
            if (!band.isEmpty() && Math.abs(fragment.y() - bandY) > Y_TOLERANCE) {
                bands.add(band);
                band = new ArrayList<>();
            }
            if (band.isEmpty()) {
                bandY = fragment.y();
            }
            band.add(fragment);
        }
        if (!band.isEmpty()) {
            bands.add(band);
        }

        List<DocumentBlock> blocks = new ArrayList<>();
        for (List<Fragment> bandFragments : bands) {
            for (List<Fragment> segment : splitByGap(bandFragments)) {
                DocumentBlock block = toBlock(segment, pageNumber);
                if (block != null) {
                    blocks.add(block);
                }
            }
        }
        return blocks;
    }

    private List<List<Fragment>> splitByGap(List<Fragment> bandFragments) {
        List<List<Fragment>> segments = new ArrayList<>();
        List<Fragment> segment = new ArrayList<>();
        float previousEnd = Float.NaN;
        for (Fragment fragment : bandFragments) {
            if (!segment.isEmpty() && fragment.x() - previousEnd > INLINE_GAP_THRESHOLD) {
                segments.add(segment);
                segment = new ArrayList<>();
            }
            segment.add(fragment);
            previousEnd = fragment.x() + fragment.width();
        }
        if (!segment.isEmpty()) {
            segments.add(segment);
        }
        return segments;
    }

    private DocumentBlock toBlock(List<Fragment> segment, int pageNumber) {
        if (segment.isEmpty()) {
            return null;
        }
        StringBuilder text = new StringBuilder();
        float previousEnd = Float.NaN;
        for (Fragment fragment : segment) {
            if (!text.isEmpty()) {
                float gap = fragment.x() - previousEnd;
                if (gap > 1.2f) {
                    text.append(' ');
                }
            }
            text.append(fragment.text());
            previousEnd = fragment.x() + fragment.width();
        }
        String value = text.toString().strip();
        if (value.isEmpty()) {
            return null;
        }
        float x = segment.get(0).x();
        float y = segment.get(0).y();
        // 注意：本机 JDK 的 Stream 没有 mapToFloat，统一用 mapToDouble 再取值。
        float width = (float) segment.stream().mapToDouble(fragment -> fragment.width()).sum();
        float fontSize = (float) segment.stream().mapToDouble(fragment -> fragment.fontSize()).max().orElse(0d);
        boolean bold = segment.stream().anyMatch(Fragment::bold);
        return new DocumentBlock(value, BlockKind.BODY, fontSize, bold, x, y, width, 0, pageNumber);
    }

    /**
     * 收集文本片段及其版面信息。
     */
    private static final class CollectingStripper extends PDFTextStripper {

        private final List<Fragment> fragments;

        CollectingStripper(List<Fragment> fragments) throws IOException {
            this.fragments = fragments;
        }

        @Override
        protected void writeString(String text, List<TextPosition> positions) {
            if (text == null || text.isBlank() || positions.isEmpty()) {
                return;
            }
            // 一个 show 操作可能跨行，先按基线分组，保证每个片段只在一行上。
            Map<Float, List<TextPosition>> byBaseline = new LinkedHashMap<>();
            for (TextPosition position : positions) {
                float key = Math.round(position.getYDirAdj() / Y_TOLERANCE);
                byBaseline.computeIfAbsent(key, key2 -> new ArrayList<>()).add(position);
            }
            for (List<TextPosition> group : byBaseline.values()) {
                TextPosition first = group.get(0);
                float width = 0f;
                for (TextPosition position : group) {
                    width += position.getWidthDirAdj();
                }
                fragments.add(new Fragment(
                        text.strip(),
                        first.getXDirAdj(),
                        first.getYDirAdj(),
                        width,
                        first.getHeightDir(),
                        isBold(first.getFont())));
            }
        }
    }

    private static boolean isBold(PDFont font) {
        if (font == null) {
            return false;
        }
        String name = font.getName();
        if (name != null && name.toUpperCase(Locale.ROOT).contains("BOLD")) {
            return true;
        }
        // 嵌入字体没有 Bold 字样时，用字体描述符里的字重判断。
        PDFontDescriptor descriptor = font.getFontDescriptor();
        return descriptor != null && descriptor.getFontWeight() >= 600;
    }

    /**
     * 文本片段及其版面信息。
     */
    private record Fragment(String text, float x, float y, float width, float fontSize, boolean bold) {
    }
}
