ALTER TABLE rubric_point ADD COLUMN full_score_word_count INT;

UPDATE rubric_point
SET point_type = 'WORD_COUNT',
    full_score_word_count = COALESCE(full_score_word_count, 200)
WHERE point_type = 'LENGTH_COVERAGE';
