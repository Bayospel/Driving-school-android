-- Sample books and questions for testing. Run after schema_rls.sql.

insert into public.driving_books (title, category, chapters, published) values
  ('Highway Code study notes', 'Highway Code',
   '["Road signs", "Traffic lights", "Right of way", "Overtaking"]', true),
  ('Vehicle manual basics', 'Manual',
   '["Dashboard", "Daily checks", "Tyres"]', true)
on conflict (title) do nothing;

-- Sample questions only. Have an instructor write and check the real bank.
with q(position, prompt, options, correct) as (values
  (1, 'What must you do at a STOP sign?',
      '["Slow down and continue", "Come to a complete stop", "Sound the horn"]'::jsonb, 1),
  (2, 'A steady red traffic light means:',
      '["Stop behind the stop line", "Proceed with care", "Speed up to clear"]'::jsonb, 0),
  (3, 'In Nigeria, vehicles drive on which side of the road?',
      '["Left", "Right", "Either"]'::jsonb, 1)
), ins as (
  insert into public.exam_questions (position, prompt, options, published)
  select position, prompt, options, true from q
  on conflict (prompt) do nothing
  returning id, prompt
)
insert into public.exam_answer_keys (question_id, correct_index)
select ins.id, q.correct from ins join q using (prompt);
