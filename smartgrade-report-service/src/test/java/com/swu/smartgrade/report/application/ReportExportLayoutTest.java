package com.swu.smartgrade.report.application;

import com.swu.smartgrade.report.infrastructure.client.BatchClient;
import com.swu.smartgrade.report.infrastructure.client.ReviewClient;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReportExportLayoutTest {
    private final BatchClient.RemoteBatch batch = new BatchClient.RemoteBatch(
            "B-INTERNAL-001", 1L, "期末考试", "Q2", "如何争做新时代好青年",
            new BigDecimal("20.00"), new BigDecimal("10.00"));
    private final ReviewClient.RemoteSummary summary = new ReviewClient.RemoteSummary(
            List.of(
                    new ReviewClient.FinalizedScore("A1", "2026100", new BigDecimal("18"), new BigDecimal("20"), 250),
                    new ReviewClient.FinalizedScore("A2", "2026104", new BigDecimal("15"), new BigDecimal("20"), 160)),
            List.of(), List.of(), 200);

    @Test
    void csvShowsQuestionMetadataOnceAndOnlyStudentAndFinalScoreInDetailRows() {
        String csv = new String(ReportApplicationService.writeCsv(batch, summary), StandardCharsets.UTF_8);

        assertThat(csv).startsWith("\uFEFF题目,题号,总分值\n"
                + "\"如何争做新时代好青年\",\"Q2\",20\n\n"
                + "学生编号,最终分\n"
                + "\"2026100\",18\n"
                + "\"2026104\",15\n");
        assertThat(csv).doesNotContain("B-INTERNAL-001").doesNotContain("满分");
    }

    @Test
    void xlsxUsesOneMergedBoldQuestionRowAndLeftAlignedTable() throws Exception {
        byte[] bytes = ReportApplicationService.writeXlsx(batch, summary);
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            var sheet = workbook.getSheetAt(0);
            var info = sheet.getRow(0).getCell(0);
            assertThat(info.getStringCellValue())
                    .isEqualTo("题目：如何争做新时代好青年    题号：Q2    总分值：20");
            assertThat(info.getCellStyle().getAlignment()).isEqualTo(HorizontalAlignment.LEFT);
            assertThat(info.getCellStyle().getFont().getBold()).isTrue();
            assertThat(info.getCellStyle().getFont().getFontHeightInPoints()).isEqualTo((short) 15);
            assertThat(sheet.getMergedRegions().stream().map(region -> region.formatAsString()).toList())
                    .containsExactly("A1:D1");

            assertThat(sheet.getRow(2).getCell(0).getStringCellValue()).isEqualTo("学生编号");
            assertThat(sheet.getRow(2).getCell(1).getStringCellValue()).isEqualTo("最终分");
            assertThat(sheet.getRow(2).getCell(0).getCellStyle().getAlignment())
                    .isEqualTo(HorizontalAlignment.LEFT);
            assertThat(sheet.getRow(2).getCell(1).getCellStyle().getAlignment())
                    .isEqualTo(HorizontalAlignment.LEFT);
            assertThat(sheet.getRow(3).getCell(0).getStringCellValue()).isEqualTo("2026100");
            assertThat(sheet.getRow(3).getCell(1).getNumericCellValue()).isEqualTo(18.0);
            assertThat(sheet.getRow(3).getCell(0).getCellStyle().getAlignment())
                    .isEqualTo(HorizontalAlignment.LEFT);
            assertThat(sheet.getRow(3).getCell(1).getCellStyle().getAlignment())
                    .isEqualTo(HorizontalAlignment.LEFT);
            assertThat(sheet.getRow(3).getCell(2)).isNull();
            assertThat(sheet.getRow(4).getCell(2)).isNull();
        }
        assertThat(new String(bytes, StandardCharsets.ISO_8859_1)).doesNotContain("B-INTERNAL-001");
    }
}
