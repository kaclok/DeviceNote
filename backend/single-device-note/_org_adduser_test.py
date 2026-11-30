import json, urllib.request, psycopg2

BASE = "http://127.0.0.1:7090"
PG = dict(host="10.8.54.24", port=5432, dbname="org", user="postgres", password="root")

TEST_UID = "990001"


def post(path, body):
    req = urllib.request.Request(BASE + path, data=json.dumps(body).encode(),
                                 headers={"Content-Type": "application/json"}, method="POST")
    try:
        with urllib.request.urlopen(req, timeout=20) as r:
            return r.status, json.loads(r.read().decode())
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read().decode())


c = psycopg2.connect(**PG)
c.autocommit = True
cur = c.cursor()

# 先清干净：谁跑这脚本都从同一状态出发
cur.execute("delete from public.t_user_org where user_id like '9900%'")
cur.execute("delete from public.t_user where user_id like '9900%'")

touched = []   # 本脚本插进去的任职 id，末尾按它精确回滚
results = []


def check(name, cond, extra=""):
    results.append((name, cond, extra))
    print(("PASS " if cond else "FAIL ") + name + (" | " + str(extra) if extra else ""))


def hit(pair):
    st, r = pair
    if r.get("code") == 200 and r.get("data", {}).get("uoId"):
        touched.append(r["data"]["uoId"])
    return pair


# 无人的叶子部门（测完不影响既有数据）
cur.execute("""
select o.org_code, o.org_name
from public.t_org o
where o.org_status = 1
  and not exists (select 1 from public.t_org ch where ch.parent_org_code = o.org_code and ch.org_status <> 3)
  and not exists (select 1 from public.t_org_relation r
                  join public.t_user_org uo on uo.org_code = r.descendant_code
                  where r.ancestor_code = o.org_code and uo.end_time is null)
order by o.org_code limit 2
""")
cands = cur.fetchall()
org1, org1_name = cands[0]
org2 = cands[1][0]
print(f"测试组织：{org1} {org1_name} / {org2}")

# 1 新工号 + 空组织 → 建账号 + 建任职
st, r = hit(post("/x/org/user/create", {"orgCode": org1, "userId": TEST_UID, "userName": "测试甲",
                                        "mobile": "19900102", "employmentType": 1,
                                        "startTime": "2026-11-01T09:00:00", "isPrimary": True}))
check("新增新工号（建账号）", r.get("code") == 200 and r["data"]["userCreated"] is True, r)
cur.execute("select pwd, user_name, mobile, user_status from public.t_user where user_id=%s", (TEST_UID,))
row = cur.fetchone()
check("t_user 落库：姓名/生日/状态 + 口令为 BCrypt",
      bool(row) and row[0].startswith("$2a$10$") and len(row[0]) == 60 and row[1:] == ("测试甲", "19900102", 1), row)
check("初始口令与返回一致", r.get("data", {}).get("initPwd") == "123456", r.get("data", {}).get("initPwd"))
cur.execute("select id, org_code, is_primary, employment_type, start_time, end_time from public.t_user_org where user_id=%s",
            (TEST_UID,))
urow = cur.fetchone()
check("t_user_org.id = user|org、在任、主职", urow and urow[0] == TEST_UID + "|" + org1 and urow[3] == 1
      and urow[4].isoformat() == "2026-11-01T09:00:00" and urow[5] is None and urow[2] is True, urow)

# 2 同工号同组织再来一次 → 用户已存在
st, r = post("/x/org/user/create", {"orgCode": org1, "userId": TEST_UID, "userName": "测试甲"})
check("重复添加 → 用户已存在", r.get("code") == 400 and r.get("message") == "用户已存在", r.get("message"))

# 3 参数校验
st, r = post("/x/org/user/create", {"orgCode": org1, "userId": "12345", "userName": "x"})
check("工号非 6 位被拒", r.get("code") == 400 and "6 位数字" in r.get("message", ""), r.get("message"))
st, r = post("/x/org/user/create", {"orgCode": org2, "userId": TEST_UID, "userName": "x", "mobile": "13800001111"})
check("生日非 8 位被拒", r.get("code") == 400 and "出生日期" in r.get("message", ""), r.get("message"))
st, r = post("/x/org/user/create", {"orgCode": org2, "userId": "990005", "userName": ""})
check("新工号缺姓名被拒", r.get("code") == 400 and "姓名不能为空" in r.get("message", ""), r.get("message"))
st, r = post("/x/org/user/create", {"orgCode": "000000", "userId": "990004", "userName": "x"})
check("组织不存在被拒", r.get("code") == 400 and "组织不存在" in r.get("message", ""), r.get("message"))

# 4 老工号：沿用账号，不覆盖姓名
cur.execute("select user_id, user_name from public.t_user where user_id not like '9900%' order by user_id limit 1")
old_uid, old_name = cur.fetchone()
st, r = hit(post("/x/org/user/create", {"orgCode": org2, "userId": old_uid, "userName": "不该覆盖的名字"}))
check("老工号新增成功且不建账号", r.get("code") == 200 and r["data"]["userCreated"] is False, r)
check("老工号姓名未被覆盖", r.get("data", {}).get("userName") == old_name, (r.get("data", {}).get("userName"), old_name))
check("老工号已有主职 → 新任职自动为兼职", r.get("data", {}).get("isPrimary") is False, r.get("data"))
st, r = post("/x/org/user/create", {"orgCode": org2, "userId": old_uid, "userName": "x"})
check("老工号重复添加 → 用户已存在", r.get("code") == 400 and r.get("message") == "用户已存在", r.get("message"))

# 5 失败要整体回滚：新工号 + 非主职（他还没有任何主职）→ 拒绝且不留账号
st, r = post("/x/org/user/create", {"orgCode": org1, "userId": "990002", "userName": "测试乙", "isPrimary": False})
check("无主职却勾非主职被拒", r.get("code") == 400 and "必须设为主职" in r.get("message", ""), r.get("message"))
cur.execute("select count(*) from public.t_user where user_id='990002'")
check("失败用例整体回滚（未留账号）", cur.fetchone()[0] == 0)
cur.execute("select count(*) from public.t_user_org where user_id='990002'")
check("失败用例整体回滚（未留任职）", cur.fetchone()[0] == 0)

# 6 停用 / 已撤销组织
cur.execute("select org_code from public.t_org where org_status = 2 limit 1")
d = cur.fetchone()
if d:
    st, r = post("/x/org/user/create", {"orgCode": d[0], "userId": "990003", "userName": "x"})
    check("停用组织被拒", r.get("code") == 400 and "停用" in r.get("message", ""), r.get("message"))
cur.execute("select org_code from public.t_org where org_status = 3 limit 1")
d = cur.fetchone()
if d:
    st, r = post("/x/org/user/create", {"orgCode": d[0], "userId": "990003", "userName": "x"})
    check("撤销组织被拒", r.get("code") == 400 and "撤销" in r.get("message", ""), r.get("message"))

# 7 主职转移：同一个人到第二个组织并勾主职 → 旧主职降级
st, r = hit(post("/x/org/user/create", {"orgCode": org2, "userId": TEST_UID, "userName": "测试甲", "isPrimary": True}))
check("第二组织设主职 → 原主职降为兼职", r.get("code") == 200 and r["data"]["isPrimary"] is True
      and r["data"]["demoted"] == 1, r.get("data"))
cur.execute("select count(*) from public.t_user_org where user_id=%s and end_time is null and is_primary", (TEST_UID,))
check("该人在任主职只剩 1 条", cur.fetchone()[0] == 1)

print("\n==== 结果 ====")
bad = [x for x in results if not x[1]]
print(f"{len(results) - len(bad)}/{len(results)} 通过")
for b in bad:
    print("FAIL:", b[0], "|", b[2])

# 清理：测试账号的任职全删（含未被 hit 记录的行），再按 id 删老工号那条，最后删账号
cur.execute("delete from public.t_user_org where user_id like '9900%'")
for i in touched:
    cur.execute("delete from public.t_user_org where id=%s", (i,))
cur.execute("delete from public.t_user where user_id like '9900%'")
cur.execute("select count(*) from public.t_user")
print("清理后 t_user =", cur.fetchone()[0], "（基线 2921）")
cur.execute("select count(*) from public.t_user_org")
print("清理后 t_user_org =", cur.fetchone()[0], "（基线 3093）")
cur.execute("select count(*) from public.t_user where user_id like '9900%'")
print("残留测试账号 =", cur.fetchone()[0])
