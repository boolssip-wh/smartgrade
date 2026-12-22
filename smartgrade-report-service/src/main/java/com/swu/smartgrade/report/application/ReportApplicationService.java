package com.swu.smartgrade.report.application;

import com.swu.smartgrade.common.api.BusinessException;
import com.swu.smartgrade.report.api.dto.*;
import com.swu.smartgrade.report.domain.ExportRecord;
import com.swu.smartgrade.report.domain.ExportRecordRepository;
import com.swu.smartgrade.report.infrastructure.client.BatchClient;
import com.swu.smartgrade.report.infrastructure.client.ReviewClient;
import com.swu.smartgrade.report.infrastructure.client.RubricClient;
import com.swu.smartgrade.common.storage.ObjectStorage;
import com.swu.smartgrade.common.event.DomainEvent;
import com.swu.smartgrade.common.event.DomainEventPublisher;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.OutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@Service
public class ReportApplicationService {
    private static final Logger log = LoggerFactory.getLogger(ReportApplicationService.class);
    private static final BigDecimal EXCELLENT_RATE = new BigDecimal("0.85");
    private static final BigDecimal GOOD_RATE = new BigDecimal("0.70");
    private static final BigDecimal PASS_RATE = new BigDecimal("0.60");
    private final ExportRecordRepository repository;
    private final BatchClient batchClient;
    private final ReviewClient reviewClient;
    private final RubricClient rubricClient;
    private final ObjectStorage storage;
    private final DomainEventPublisher events;

    public ReportApplicationService(ExportRecordRepository repository,
                                    BatchClient batchClient,
                                    ReviewClient reviewClient,
                                    RubricClient rubricClient,
                                    ObjectStorage storage, DomainEventPublisher events) {
        this.repository = repository;
        this.batchClient = batchClient;
        this.reviewClient = reviewClient;
        this.rubricClient = rubricClient;
        this.storage = storage;
        this.events = events;
    }

    @Transactional
    public ExportCreated create(Long teacherId, CreateExportRequest request) {
        ReviewClient.RemoteSummary summary = loadSummary(request.batchId());
        BatchClient.RemoteBatch batch = loadBatch(request.batchId());
        ExportRecord record = new ExportRecord();
        record.setExportId(id("X"));
        record.setBatchId(request.batchId());
        record.setTeacherId(teacherId);
        record.setFormat(request.format());
        record.setStatus("RUNNING");
        record.setAuditId(id("AU"));
        record.setCreatedAt(LocalDateTime.now());
        record.setExpiresAt(LocalDateTime.now().plusDays(7));
        repository.save(record);
        try {
            String extension = "XLSX".equals(request.format()) ? ".xlsx" : ".csv";
            byte[] bytes;
            if ("XLSX".equals(request.format())) {
                bytes = writeXlsx(batch, summary);
            } else {
                bytes = writeCsv(batch, summary);
            }
            record.setFileKey(storage.store("exports/" + record.getExportId() + extension, bytes,
                    "XLSX".equals(request.format()) ? "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                            : "text/csv; charset=UTF-8"));
            record.setStatus("COMPLETED");
        } catch (Exception ex) {
            record.setStatus("FAILED");
        }
        repository.save(record);
        boolean completed = "COMPLETED".equals(record.getStatus());
        events.publish(new DomainEvent(record.getExportId(), completed ? "report.completed" : "report.failed",
                teacherId, record.getBatchId(), completed ? "成绩导出完成" : "成绩导出失败",
                completed ? "成绩文件已生成，可在七天内下载。" : "导出文件生成失败，请重试。"));
        return new ExportCreated(record.getExportId(), record.getStatus(), null);
    }

    @Transactional(readOnly = true)
    public ExportView get(Long teacherId, String exportId) {
        ExportRecord record = requireOwned(teacherId, exportId);
        String downloadUrl = "COMPLETED".equals(record.getStatus())
                ? "/api/reports/exports/" + exportId + "/download" : null;
        return new ExportView(record.getExportId(), record.getStatus(), downloadUrl,
                record.getExpiresAt().atZone(ZoneId.systemDefault()).toOffsetDateTime(), record.getAuditId());
    }

    @Transactional(readOnly = true)
    public Resource download(Long teacherId, String exportId) {
        ExportRecord record = requireOwned(teacherId, exportId);
        if (!"COMPLETED".equals(record.getStatus()) || record.getFileKey() == null) {
            throw BusinessException.conflict("导出文件尚未生成");
        }
        if (record.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw BusinessException.conflict("导出文件下载地址已过期，请重新导出");
        }
        return new ByteArrayResource(storage.read(record.getFileKey()));
    }

    @Transactional(readOnly = true)
    public String filename(Long teacherId, String exportId) {
        ExportRecord record = requireOwned(teacherId, exportId);
        return "smartgrade-" + record.getBatchId() + ("XLSX".equals(record.getFormat()) ? ".xlsx" : ".csv");
    }

    @Transactional(readOnly = true)
    public InsightsView insights(String batchId) {
        ReviewClient.RemoteSummary summary = loadSummary(batchId);
        List<ReviewClient.FinalizedScore> scores = summary.finalScores();
        BigDecimal average = scores.isEmpty() ? BigDecimal.ZERO
                : scores.stream().map(ReviewClient.FinalizedScore::finalScore)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(scores.size()), 2, RoundingMode.HALF_UP);
        BigDecimal highest = scores.stream().map(ReviewClient.FinalizedScore::finalScore)
                .max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        BigDecimal lowest = scores.stream().map(ReviewClient.FinalizedScore::finalScore)
                .min(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        BigDecimal maxScore = scores.stream().map(ReviewClient.FinalizedScore::maxScore)
                .max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        long excellent = scores.stream().filter(score -> scoreRate(score) >= 0.85).count();
        long good = scores.stream().filter(score -> scoreRate(score) >= 0.70 && scoreRate(score) < 0.85).count();
        long pass = scores.stream().filter(score -> scoreRate(score) >= 0.60 && scoreRate(score) < 0.70).count();
        long improve = scores.size() - excellent - good - pass;
        List<ScoreBand> scoreBands = List.of(
                scoreBand("excellent", "优秀", "≥85%", maxScore,
                        EXCELLENT_RATE, null, excellent, scores.size()),
                scoreBand("good", "良好", "70%～<85%", maxScore,
                        GOOD_RATE, EXCELLENT_RATE, good, scores.size()),
                scoreBand("pass", "及格", "60%～<70%", maxScore,
                        PASS_RATE, GOOD_RATE, pass, scores.size()),
                scoreBand("improve", "待提升", "<60%", maxScore,
                        null, PASS_RATE, improve, scores.size())
        );
        List<PointInsight> points = summary.pointMissRates().stream()
                .map(rate -> new PointInsight(rate.pointId(), rate.pointName(),
                        summary.pointMissCounts().stream()
                                .filter(count -> count.pointId().equals(rate.pointId()))
                                .mapToLong(ReviewClient.PointMissCount::missCount).findFirst().orElse(0),
                        rate.missRate()))
                .toList();
        Integer requiredWordCount = requiredWordCount(batchId, summary);
        WordCountInsight wordCountInsight = wordCountInsight(scores, requiredWordCount);
        return new InsightsView(average, highest, lowest, maxScore, scores.size(),
                scoreBands, points, wordCountInsight);
    }

    static WordCountInsight wordCountInsight(List<ReviewClient.FinalizedScore> scores,
                                             Integer requiredWordCount) {
        if (requiredWordCount == null || requiredWordCount < 1) {
            return new WordCountInsight(null, 0, 0, 0, 0);
        }
        long reached = scores.stream()
                .filter(score -> score.characterCount() >= requiredWordCount)
                .count();
        long below = scores.size() - reached;
        double total = scores.size();
        return new WordCountInsight(requiredWordCount, reached, total == 0 ? 0 : reached / total,
                below, total == 0 ? 0 : below / total);
    }

    private Integer requiredWordCount(String batchId, ReviewClient.RemoteSummary summary) {
        if (summary.requiredWordCount() != null && summary.requiredWordCount() > 0) {
            return summary.requiredWordCount();
        }
        try {
            RubricClient.RemoteRubric rubric = rubricClient.current(batchId).data();
            if (rubric == null || rubric.points() == null) {
                return null;
            }
            return rubric.points().stream()
                    .filter(point -> "WORD_COUNT".equalsIgnoreCase(point.pointType())
                            || "LENGTH_COVERAGE".equalsIgnoreCase(point.pointType()))
                    .map(RubricClient.RemotePoint::fullScoreWordCount)
                    .filter(value -> value != null && value > 0)
                    .findFirst()
                    .orElse(null);
        } catch (Exception ex) {
            log.warn("读取批次 {} 的字数线失败，统计报告继续返回其他指标: {}", batchId, ex.getMessage());
            return null;
        }
    }

    private double scoreRate(ReviewClient.FinalizedScore score) {
        if (score.maxScore() == null || score.maxScore().compareTo(BigDecimal.ZERO) <= 0) {
            return 0;
        }
        return score.finalScore().divide(score.maxScore(), 6, RoundingMode.HALF_UP).doubleValue();
    }

    private ScoreBand scoreBand(String key, String label, String rateRange, BigDecimal maxScore,
                                BigDecimal lowerRate, BigDecimal upperRate, long count, int total) {
        double percentage = total == 0 ? 0 : (double) count / total;
        return new ScoreBand(key, label, rateRange, scoreRange(maxScore, lowerRate, upperRate),
                count, percentage);
    }

    static String scoreRange(BigDecimal maxScore, BigDecimal lowerRate, BigDecimal upperRate) {
        if (maxScore == null || maxScore.compareTo(BigDecimal.ZERO) <= 0) {
            return "—";
        }
        int lower = lowerRate == null ? 0
                : maxScore.multiply(lowerRate).setScale(0, RoundingMode.CEILING).intValueExact();
        if (upperRate == null) {
            return "≥" + lower + "分";
        }
        int upper = maxScore.multiply(upperRate)
                .setScale(0, RoundingMode.CEILING).intValueExact() - 1;
        if (upper < lower) {
            return "—";
        }
        return lower + "–" + upper + "分";
    }

    private ReviewClient.RemoteSummary loadSummary(String batchId) {
        ReviewClient.RemoteSummary summary = reviewClient.summary(batchId).data();
        if (summary == null) {
            throw BusinessException.notFound("该批次没有可统计结果");
        }
        return summary;
    }

    private BatchClient.RemoteBatch loadBatch(String batchId) {
        BatchClient.RemoteBatch batch = batchClient.detail(batchId).data();
        if (batch == null) {
            throw BusinessException.unavailable("批次信息服务暂时不可用，无法读取题目信息");
        }
        return batch;
    }

    private ExportRecord requireOwned(Long teacherId, String exportId) {
        ExportRecord record = repository.findById(exportId)
                .orElseThrow(() -> BusinessException.notFound("导出任务不存在"));
        if (!teacherId.equals(record.getTeacherId())) {
            throw BusinessException.forbidden("不能下载其他教师的导出文件");
        }
        return record;
    }

    static byte[] writeCsv(BatchClient.RemoteBatch batch, ReviewClient.RemoteSummary summary) {
        StringBuilder csv = new StringBuilder("\uFEFF题目,题号,总分值\n");
        csv.append(csvCell(batch.questionTitle())).append(',')
                .append(csvCell(batch.questionNo())).append(',')
                .append(number(batch.maxScore())).append("\n\n");
        csv.append("学生编号,最终分\n");
        for (ReviewClient.FinalizedScore score : summary.finalScores()) {
            csv.append(csvCell(score.studentNo())).append(',').append(score.finalScore())
                    .append('\n');
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String csvCell(String value) {
        String safe = value == null ? "" : value;
        if (safe.matches("^[=+@\\-].*")) safe = "'" + safe;
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    static byte[] writeXlsx(BatchClient.RemoteBatch batch, ReviewClient.RemoteSummary summary) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("成绩");
            CellStyle infoStyle = workbook.createCellStyle();
            var infoFont = workbook.createFont();
            infoFont.setFontName("Microsoft YaHei");
            infoFont.setBold(true);
            infoFont.setFontHeightInPoints((short) 15);
            infoStyle.setFont(infoFont);
            infoStyle.setAlignment(HorizontalAlignment.LEFT);
            infoStyle.setVerticalAlignment(VerticalAlignment.CENTER);

            Row info = sheet.createRow(0);
            info.setHeightInPoints(32);
            var infoCell = info.createCell(0);
            infoCell.setCellValue("题目：" + safeText(batch.questionTitle())
                    + "    题号：" + safeText(batch.questionNo())
                    + "    总分值：" + number(batch.maxScore()));
            infoCell.setCellStyle(infoStyle);
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 3));

            CellStyle headerStyle = workbook.createCellStyle();
            var headerFont = workbook.createFont();
            headerFont.setFontName("Microsoft YaHei");
            headerFont.setBold(true);
            headerFont.setFontHeightInPoints((short) 12);
            headerStyle.setFont(headerFont);
            headerStyle.setAlignment(HorizontalAlignment.LEFT);
            headerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            applyBottomBorder(headerStyle);

            CellStyle dataStyle = workbook.createCellStyle();
            var dataFont = workbook.createFont();
            dataFont.setFontName("Microsoft YaHei");
            dataFont.setFontHeightInPoints((short) 11);
            dataStyle.setFont(dataFont);
            dataStyle.setAlignment(HorizontalAlignment.LEFT);
            dataStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            applyBottomBorder(dataStyle);

            Row header = sheet.createRow(2);
            header.setHeightInPoints(24);
            header.createCell(0).setCellValue("学生编号");
            header.createCell(1).setCellValue("最终分");
            header.getCell(0).setCellStyle(headerStyle);
            header.getCell(1).setCellStyle(headerStyle);
            int rowIndex = 3;
            for (ReviewClient.FinalizedScore item : summary.finalScores()) {
                Row row = sheet.createRow(rowIndex++);
                row.setHeightInPoints(22);
                row.createCell(0).setCellValue(item.studentNo());
                row.createCell(1).setCellValue(item.finalScore().doubleValue());
                row.getCell(0).setCellStyle(dataStyle);
                row.getCell(1).setCellStyle(dataStyle);
            }
            sheet.setColumnWidth(0, 26 * 256);
            sheet.setColumnWidth(1, 16 * 256);
            sheet.setColumnWidth(2, 14 * 256);
            sheet.setColumnWidth(3, 14 * 256);
            workbook.write(output);
            return output.toByteArray();
        }
    }

    private static String number(BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }

    private static String safeText(String value) {
        return value == null ? "" : value.trim();
    }

    private static void applyBottomBorder(CellStyle style) {
        style.setBorderBottom(BorderStyle.THIN);
        style.setBottomBorderColor(IndexedColors.GREY_40_PERCENT.getIndex());
    }

    private String id(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
    }
}
