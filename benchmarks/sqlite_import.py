"""Approximate Room query costs on desktop SQLite. No device or diary files."""
import sqlite3
import statistics
import time

db = sqlite3.connect(":memory:")
db.executescript("""
CREATE TABLE attacks(id INTEGER PRIMARY KEY,epochDay INTEGER,timeMillis INTEGER,
quick INTEGER, mode TEXT,medications TEXT,relief TEXT,intensity INTEGER,scaleMax INTEGER,
note TEXT,locations TEXT,painTypes TEXT,symptoms TEXT,triggers TEXT,duration TEXT);
CREATE INDEX index_attacks_timeMillis ON attacks(timeMillis);
CREATE INDEX index_attacks_epochDay ON attacks(epochDay);
""")
db.executemany("INSERT INTO attacks VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", (
    (i, i // 2, i * 3600000, 0, "STANDARD", "[]", None, 4, 10, "пример" * 10,
     "[]", "[]", "[]", "[]", None) for i in range(5000)
))


def bench(sql, result):
    timings = []
    for _ in range(21):
        start = time.perf_counter()
        values = result(db.execute(sql))
        timings.append((time.perf_counter() - start) * 1000)
    print(sql, round(statistics.median(timings[1:]), 3), "ms")
    return values


old = bench("SELECT * FROM attacks ORDER BY timeMillis", lambda rows: {r[2] // 60000 for r in rows})
new = bench("SELECT timeMillis / 60000 FROM attacks", lambda rows: {r[0] for r in rows})
assert old == new
period = " FROM attacks WHERE epochDay BETWEEN 100 AND 189"
old = bench("SELECT *" + period + " ORDER BY timeMillis", lambda rows: len({r[1] for r in rows}))
new = bench("SELECT COUNT(DISTINCT epochDay)" + period, lambda rows: rows.fetchone()[0])
assert old == new == 90
