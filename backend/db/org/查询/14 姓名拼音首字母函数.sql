-- 姓名拼音首字母：给人员列表的字母索引栏用（/x/org/users?initial=C）
--
-- 为什么在库里算：人员列表是服务端分页，按首字母筛选必须落到 SQL 的 WHERE 上；
-- 前端算出来的首字母只能当装饰，点字母筛不出整库的人。
--
-- 怎么算：GBK 一级汉字（0xB0A1~0xD7F9）本身是按拼音顺序排列的，所以取第一个字的
--         双字节值，落在哪个区间就是哪个首字母 —— 与 MySQL 里那套 CONVERT(... GBK) 老办法同源。
--         GBK 双字节 = 高字节 * 256 + 低字节；区间值见函数体。
-- 脏数据：库里有一条姓名带零宽空格的（\u200b周文成）。任何无法转成 GBK 的字符
--         （零宽字符、emoji、生僻扩展区汉字）都会让 convert_to 抛异常，
--         所以这里用 BEGIN...EXCEPTION 兜住，返回 '#'，绝不让一条脏数据把整页查询打挂。
-- 口径：非汉字（字母 / 数字 / 空串）同样返回 '#'；多音字按字面首音，不做语义纠正。
create or replace function public.py_initial(p_name text) returns char(1)
    language plpgsql
    immutable
as
$$
declare
    b bytea;
    v int;
    c text;
begin
    if p_name is null or btrim(p_name) = '' then
        return '#';
    end if;
    -- 先剔掉看不见的字符，否则「\u200b周文成」会被当成非汉字
    c := substr(ltrim(btrim(p_name), E' \t\r\n\u200b\u200c\u200d\ufeff'), 1, 1);
    if c is null or c = '' then
        return '#';
    end if;
    begin
        b := convert_to(c, 'GBK');
    exception
        when others then
            return '#';
    end;
    if b is null or length(b) < 2 then
        return '#';   -- 单字节（ASCII 字母数字）
    end if;
    v := get_byte(b, 0) * 256 + get_byte(b, 1);
    if v < 45217 then
        return '#';   -- 0xB0A1 之前不是一级汉字
    elsif v < 45253 then return 'A';   -- 0xB0C5
    elsif v < 45761 then return 'B';   -- 0xB2C1
    elsif v < 46318 then return 'C';   -- 0xB4EE
    elsif v < 46826 then return 'D';   -- 0xB6EA
    elsif v < 47010 then return 'E';   -- 0xB7A2
    elsif v < 47297 then return 'F';   -- 0xB8C1
    elsif v < 47614 then return 'G';   -- 0xB9FE
    elsif v < 48119 then return 'H';   -- 0xBBF7
    elsif v < 49062 then return 'J';   -- 0xBFA6
    elsif v < 49324 then return 'K';   -- 0xC0AC
    elsif v < 49896 then return 'L';   -- 0xC2E8
    elsif v < 50371 then return 'M';   -- 0xC4C3
    elsif v < 50614 then return 'N';   -- 0xC5B6
    elsif v < 50622 then return 'O';   -- 0xC5BE
    elsif v < 50906 then return 'P';   -- 0xC6DA
    elsif v < 51387 then return 'Q';   -- 0xC8BB
    elsif v < 51446 then return 'R';   -- 0xC8F6
    elsif v < 52218 then return 'S';   -- 0xCBFA
    elsif v < 52698 then return 'T';   -- 0xCDDA
    elsif v < 52980 then return 'W';   -- 0xCEF4
    elsif v < 53689 then return 'X';   -- 0xD1B9
    elsif v < 54481 then return 'Y';   -- 0xD4D1
    else
        return 'Z';
    end if;
end;
$$;

comment on function public.py_initial(text) is '姓名拼音首字母（A~Z，非汉字为 #）；人员列表字母索引栏用';

-- 自检：张=Z 李=L 安=A 欧阳=O，零宽字符不影响
-- select public.py_initial('张'), public.py_initial('李'), public.py_initial('安'), public.py_initial('欧阳'), public.py_initial(E'\u200b周文成');
