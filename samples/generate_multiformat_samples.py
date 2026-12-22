from __future__ import annotations

import json
import sys
import zipfile
from pathlib import Path

from PIL import Image


ROOT = Path(__file__).resolve().parent
sys.path.insert(0, str(ROOT))
import generate_answer_sheets as base


TEXTS = {
    "2026201": (
        "新时代好青年首先要树立远大理想。我要把个人成长融入强国建设与民族复兴，"
        "坚定听党话、跟党走的信念，在专业学习中明确前进方向。作为入党积极分子，"
        "我应当敢担当，主动承担班级服务和志愿工作任务，遇到问题不推诿，在集体需要时站出来。"
        "学习和实践不会总是一帆风顺，我要保持艰苦奋斗的作风，面对困难不退缩，"
        "在持续训练中提升本领。肯奋斗不是一句口号，而是每天落实学习计划、参与社会实践，"
        "再认真复盘改进。我会把个人理想落实到具体行动中，以新时代好青年的标准严格要求自己，"
        "在服务同学和社会中接受锻炼，争取早日成为合格的共产党员。"
    ),
    "2026202": (
        "新时代好青年首先要树立远大理想。我要把个人成长融入强国建设与民族复兴，"
        "坚定听党话、跟党走的信念，在专业学习中树立清晰目标。作为入党积极分子，"
        "我应当敢担当，主动承担班级服务和志愿工作任务，遇到问题不推诿，在集体需要时挺身而出。"
        "学习和实践不会总是一帆风顺，我要保持艰苦奋斗的作风，面对困难不退缩，"
        "在持续训练中提升本领。肯奋斗不是一句口号，而是每天完成学习计划、参与社会实践，"
        "再及时复盘改进。我会把个人理想落实到具体行动中，以新时代好青年的标准严格要求自己，"
        "在服务同学和社会中接受锻炼，争取早日成为合格的共产党员。"
    ),
    "2026203": (
        "新时代好青年首先要树立远大理想。我要把个人成长融入强国建设与民族复兴，"
        "坚定听党话、跟党走的信念，在专业学习中明确努力方向。作为入党积极分子，"
        "我应当敢担当，主动承担班级服务与志愿工作任务，遇到问题不推诿，在集体需要时站出来。"
        "学习和实践不会总是一帆风顺，我要保持艰苦奋斗的作风，面对困难不退缩，"
        "在持续训练中提升本领。肯奋斗不是一句口号，而是每天落实学习计划、参与社会实践，"
        "再及时总结改进。我会把个人理想落实到具体行动中，以新时代好青年的标准严格要求自己，"
        "在服务同学和社会中接受锻炼，争取早日成为合格的共产党员。"
    ),
    "2026204": (
        "新时代好青年首先要树立远大理想。我要把个人成长融入强国建设与民族复兴，"
        "坚定听党话、跟党走的信念，在专业学习中树立明确目标。作为入党积极分子，"
        "我应当敢担当，主动承担班级服务和志愿工作任务，遇到问题不推诿，在集体需要时勇敢站出来。"
        "学习和实践不会总是一帆风顺，我要保持艰苦奋斗的作风，面对困难不退缩，"
        "在持续训练中提升本领。肯奋斗不是一句口号，而是每天执行学习计划、参与社会实践，"
        "再认真复盘改进。我会把个人理想落实到具体行动中，以新时代好青年的标准严格要求自己，"
        "在服务同学和社会中接受锻炼，争取早日成为合格的共产党员。"
    ),
    "2026205": (
        "新时代好青年首先要树立远大理想。我要把个人成长融入强国建设与民族复兴，"
        "坚定听党话、跟党走的信念，在专业学习中树立清晰目标。作为入党积极分子，"
        "我应当敢担当，主动承担班级服务和志愿工作任务，遇到问题不推诿，在集体需要时站出来。"
        "学习和实践不会总是一帆风顺，我要保持艰苦奋斗的作风，面对困难不退缩，"
        "在持续训练中提升本领。肯奋斗不是一句口号，而是每天完成学习计划、参加社会实践，"
        "再复盘改进。我会把个人理想落实到具体行动中，以新时代好青年的标准严格要求自己，"
        "在服务同学和社会中接受锻炼，争取早日成为合格的共产党员。"
    ),
    "2026207": (
        "新时代好青年首先要树立远大理想。我要把个人成长融入强国建设与民族复兴，"
        "坚定听党话、跟党走的信念，在专业学习中明确目标。作为入党积极分子，"
        "我应当敢担当，主动承担班级服务和志愿工作任务，遇到问题不推诿，在集体需要时站出来。"
        "学习和实践不会总是一帆风顺，我要保持艰苦奋斗的作风，面对困难不退缩，"
        "在持续训练中提升本领。肯奋斗不是一句口号，而是每天落实学习计划、参与社会实践，"
        "再复盘改进。我会把个人理想落实到具体行动中，以新时代好青年的标准严格要求自己，"
        "争取早日成为合格的共产党员。"
    ),
    "2026208": (
        "新时代好青年首先要树立远大理想。我要把个人成长融入强国建设与民族复兴，"
        "坚定听党话、跟党走的信念，在专业学习中树立清晰目标。作为入党积极分子，"
        "我应当敢担当，主动承担班级服务和志愿工作任务，遇到问题不推诿，在集体需要时站出来。"
        "学习和实践不会总是一帆风顺，我要保持艰苦奋斗的作风，面对困难不退缩，"
        "在持续训练中提升本领。我也会把目标落实到每天的行动中，认真完成学习计划，"
        "参加社会实践，及时总结不足。我会以新时代好青年的标准严格要求自己，"
        "在服务同学和社会中接受锻炼，争取早日成为合格的共产党员。"
    ),
}


def spec(student_no: str, text: str, seed: int, smudge: str) -> base.AnswerSpec:
    return base.AnswerSpec(
        student_no=student_no,
        font_file="STKAITI.TTF",
        font_size=58,
        seed=seed,
        ink_alpha=228 + seed % 12,
        margin_top=230,
        line_gap=22,
        smudge=smudge,
        text=text,
    )


def text_summary(file_name: str, student_no: str, content: str, note: str) -> dict[str, object]:
    return {
        "file": file_name,
        "studentNo": student_no,
        "format": Path(file_name).suffix.removeprefix(".").upper(),
        "characters": base.normalized_char_count(content),
        "contentHits": base.expected_hits(content),
        "contentHitCount": len(base.expected_hits(content)),
        "expectedSuggestedScore": base.calculate_expected_score(content),
        "note": note,
    }


def image_summary(file_name: str, rendered: dict[str, object], note: str) -> dict[str, object]:
    return {
        **rendered,
        "file": file_name,
        "format": Path(file_name).suffix.removeprefix(".").upper(),
        "note": note,
    }


def main() -> None:
    source = ROOT / "2026100.jpg"
    if not source.exists():
        raise FileNotFoundError(f"缺少基准样例：{source}")

    # TXT
    txt_path = ROOT / "2026201.txt"
    txt_path.write_text(TEXTS["2026201"], encoding="utf-8")
    samples = [
        text_summary(txt_path.name, "2026201", TEXTS["2026201"], "基于2026100作答改写，保留四个内容要点"),
    ]

    # JPG / JPEG / PNG：沿用2026100的字体与页面版式，文字和书写扰动略有区别。
    image_specs = [
        ("2026202", ".jpg", 2, "bottom", "JPEG图片，调整了部分措辞"),
        ("2026203", ".jpeg", 3, "right", "JPEG扩展名样例，调整了连接词和行动表述"),
        ("2026204", ".png", 4, "left", "PNG样例，调整了部分修饰语"),
    ]
    for student_no, extension, seed, smudge, note in image_specs:
        rendered = base.render(spec(student_no, TEXTS[student_no], seed, smudge))
        generated = ROOT / f"{student_no}.jpg"
        target = ROOT / f"{student_no}{extension}"
        if extension == ".jpg":
            target = generated
        else:
            with Image.open(generated) as image:
                if extension == ".jpeg":
                    image.convert("RGB").save(target, "JPEG", quality=94, subsampling=0, optimize=True)
                elif extension == ".png":
                    image.convert("RGB").save(target, "PNG", optimize=True)
            generated.unlink()
        samples.append(image_summary(target.name, rendered, note))

    # PDF：生成与2026100风格一致的单页扫描式PDF。
    pdf_no = "2026205"
    rendered_pdf = base.render(spec(pdf_no, TEXTS[pdf_no], 5, "none"))
    generated_pdf_source = ROOT / f"{pdf_no}.jpg"
    pdf_target = ROOT / f"{pdf_no}.pdf"
    with Image.open(generated_pdf_source) as image:
        image.convert("RGB").save(pdf_target, "PDF", resolution=210.0, quality=94)
    generated_pdf_source.unlink()
    samples.append(image_summary(pdf_target.name, rendered_pdf, "单页扫描式PDF，调整了部分作答措辞"))

    # ZIP：两个独立TXT，学生编号和作答内容均不同，第二份只保留三个内容要点。
    zip_entries = [
        ("2026207.txt", TEXTS["2026207"], "四个内容要点，措辞与2026200系列其他样例不同"),
        ("2026208.txt", TEXTS["2026208"], "三个内容要点，未使用肯奋斗相关关键词，便于观察初筛差异"),
    ]
    zip_target = ROOT / "2026206.zip"
    with zipfile.ZipFile(zip_target, "w", compression=zipfile.ZIP_DEFLATED) as archive:
        for entry_name, content, _ in zip_entries:
            archive.writestr(entry_name, content.encode("utf-8"))

    manifest = {
        "source": source.name,
        "description": "以2026100为母本的多格式样例；每个顶层文件和ZIP内文件的编号均不重复。",
        "samples": samples,
        "archive": {
            "file": zip_target.name,
            "studentNo": "2026206",
            "format": "ZIP",
            "entries": [
                text_summary(entry_name, Path(entry_name).stem, content, note)
                for entry_name, content, note in zip_entries
            ],
        },
    }
    (ROOT / "多格式样例清单.json").write_text(
        json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    print(json.dumps(manifest, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
