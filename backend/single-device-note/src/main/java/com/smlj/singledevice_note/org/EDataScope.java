package com.smlj.singledevice_note.org;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum EDataScope {
    /**
     * 哨兵：<strong>不是</strong>合法档位。
     * <p>两个用途：① 库里 data_scope 为空 / 未知编号时的统一表示（见 {@link #of}），按最严处理；
     * ② {@code @RequirePermission#minScope} 的默认值，表示「本接口不额外要求范围」。
     */
    NONE(0, "未设置"),

    SELF(1, "本人"),
    /**
     * 含全部下级部门 / 分厂 / 中心（BFS 展开，不写死层数）
     */
    DEPT(2, "本部门"),
    /**
     * 起点向上定位到的公司节点，取其整棵子树
     */
    COMPANY(3, "本公司");

    // 自定义状态码（与库中 data_scope 的取值一致）
    private final int code;
    // 自定义描述
    private final String label;

    /**
     * 按库值解析。null / 未知编号一律返回 {@link #NONE}，<strong>绝不返回 null</strong> ——
     * 调用处无需判空，也堵住"忘了判空就当默认档放行"这类越权写法。
     */
    public static EDataScope of(Integer code) {
        if (code != null) {
            for (EDataScope s : values()) {
                if (s != NONE && s.code == code) {
                    return s;
                }
            }
        }
        return NONE;
    }

    /**
     * 是否为合法档位（{@link #NONE} 不是）。写入侧的入参校验、展开前的合法性判定都用它。
     */
    public boolean isValid() {
        return this != NONE;
    }

    /**
     * 本档位是否「不小于」min（编号即包含序）。NONE 不满足任何真实档位 → fail-closed。
     */
    public boolean atLeast(EDataScope min) {
        return min != null && this.code >= min.code;
    }
}
