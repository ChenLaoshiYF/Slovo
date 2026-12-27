#!/bin/bash
set -euo pipefail
tmp="$(mktemp -d)"
export MODULE="$tmp"
python3 - <<'PY'
from pathlib import Path
import os
root=Path('apple/Slovo')
tmp=Path(os.environ['MODULE'])
library=(root/'Library.swift').read_text()
course=(root/'Course.swift').read_text()
resource=library[library.index("enum Resource {"):library.index("struct Card:")]
domain='private let isolated = UserDefaults(suiteName: "SlovoTests." + UUID().uuidString)!\n'
# Use the production grading, progress storage and quiz builder. Scope writes to test defaults.
logic=course[:course.index("struct CoursePage:")].replace("UserDefaults.standard", "isolated")
assert logic.count("isolated.")==2
(tmp/'main.swift').write_text('import Foundation\n'+domain+resource+logic)
(tmp/'Content').symlink_to((root/'Content').resolve(),target_is_directory=True)
PY
cat >> "$tmp/main.swift" <<'SWIFT'
private func check() throws {
    let lessons = try LearningSet()
    precondition(lessons.stages.count == 6 && lessons.units.count == 36)
    var ids = Set<Int>()
    var log = CourseLog()
    precondition(log.report.stars.isEmpty)
    for n in lessons.units.indices {
        let unit = lessons.units[n]
        let questions = lessons.lesson(n)
        precondition(n == 0 || log.report.stars[n-1] != nil)
        precondition(questions.count == (n < 12 ? 3 : 4))
        for (i, q) in questions.enumerated() {
            precondition(ids.insert(q.id).inserted)
            precondition(q.options.count == 3 && Set(q.options).count == 3)
            precondition(q.listening == (i == 2))
            precondition(!q.text.isEmpty && !q.audio.isEmpty && !q.note.isEmpty)
            if i < 3 {
                let ru = unit.items[i][0], zh = unit.items[i][1]
                precondition(q.audio == ru && q.text == (i == 1 ? zh : ru))
                precondition(q.correct == (i == 1 ? ru : zh))
            } else {
                precondition(q.correct == unit.gap?.answers.first && !q.audio.contains("___"))
            }
            log.grade(q, firstTry:i != 0, lesson:n, index:i, count:questions.count, errors:1)
            log = CourseLog()
            precondition(log.report.solved.contains(q.id))
            if i+1 < questions.count {
                precondition(log.report.next[n] == i+1 && log.report.errors[n] == 1)
            } else {
                precondition(log.report.stars[n] == 2 && log.report.next[n] == nil && log.report.errors[n] == nil)
            }
        }
        precondition(log.report.missed.contains(questions[0].id))
        for (i, q) in questions.enumerated() {
            log.grade(q, firstTry:true, lesson:n, index:i, count:questions.count, errors:0)
        }
        log = CourseLog()
        precondition(log.report.stars[n] == 3 && log.report.missed.isEmpty)
        print("LEVEL", n+1, unit.title, questions.count, "PASS")
    }
    precondition(ids.count == 132 && log.report.solved == ids && log.report.stars.count == 36)
    let drills = lessons.groups.flatMap(lessons.practice)
    precondition(drills.count == 100 && Set(drills.map(\.id)).isDisjoint(with: ids))
    print("PASS 36 levels / 132 questions / retry, stars, progress reload / 100 contrast drills")
}
try check()
SWIFT
xcrun swiftc "$tmp/main.swift" -o "$tmp/course-check"
"$tmp/course-check" | tee course-check.log
