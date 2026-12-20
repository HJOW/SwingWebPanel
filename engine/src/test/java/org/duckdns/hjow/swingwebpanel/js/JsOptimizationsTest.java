package org.duckdns.hjow.swingwebpanel.js;

import org.duckdns.hjow.swingwebpanel.js.embed.JsEngine;
import org.duckdns.hjow.swingwebpanel.testing.Block;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks the per-realm optimization switch (plan item P66-01-c): the initial setting comes from the system property, each
 * realm has its own setting, and a script gives the same result in both settings.
 * <p>
 * realm 단위 최적화 스위치를 확인한다(계획 항목 P66-01-c): 처음 설정은 시스템 속성에서 오고, realm 마다 설정이 따로 있으며,
 * 스크립트는 두 설정에서 같은 결과를 낸다.
 */
public class JsOptimizationsTest {

    /**
     * Creates the suite.
     * <p>
     * 스위트를 만든다.
     */
    public JsOptimizationsTest() {
    }

    /**
     * Runs a body with the system property set to a value (null removes it) and restores the earlier value.
     * <p>
     * 시스템 속성을 주어진 값으로 두고(null 이면 지우고) 본문을 실행한 뒤 이전 값을 되돌린다.
     *
     * @param value the property value or null / 속성 값 또는 null
     * @param body  the code to run / 실행할 코드
     */
    private static void withProperty(String value, Runnable body) {
        String before = System.getProperty(JsOptimizations.PROPERTY);
        try {
            if (value == null) {
                System.clearProperty(JsOptimizations.PROPERTY);
            } else {
                System.setProperty(JsOptimizations.PROPERTY, value);
            }
            body.run();
        } finally {
            if (before == null) {
                System.clearProperty(JsOptimizations.PROPERTY);
            } else {
                System.setProperty(JsOptimizations.PROPERTY, before);
            }
        }
    }

    /**
     * The regression JVM's realms follow the setting that the build passed in.
     * <p>
     * 회귀 JVM 의 realm 은 빌드가 넘긴 설정을 따른다.
     */
    public void testRealmFollowsTheConfiguredSetting() {
        String configured = System.getProperty(JsOptimizations.PROPERTY);
        int expected = configured == null ? JsOptimizations.ALL : JsOptimizations.parse(configured);
        Check.equal(expected, JsRealm.create().getOptimizations().getEnabled(), "a new realm uses the configured groups");
        Check.equal(expected, new JsEngine().getRealm().getOptimizations().getEnabled(), "the embedding API uses them too");
    }

    /**
     * The property accepts all, none and group lists, and is read when a realm is created.
     * <p>
     * 속성은 all, none, 묶음 목록을 받으며 realm 을 만들 때 읽는다.
     */
    public void testPropertyValues() {
        withProperty(null, new Runnable() {
            public void run() {
                Check.equal("all", new JsRealm().getOptimizations().toString(), "no property means all groups");
            }
        });
        withProperty("none", new Runnable() {
            public void run() {
                JsOptimizations o = new JsRealm().getOptimizations();
                Check.equal(0, o.getEnabled(), "none turns every group off");
                Check.equal("none", o.toString(), "text of the empty setting");
            }
        });
        withProperty(" slots , fast-paths ", new Runnable() {
            public void run() {
                JsOptimizations o = new JsRealm().getOptimizations();
                Check.isTrue(o.isEnabled(JsOptimizations.FAST_PATHS), "fast paths listed");
                Check.isTrue(o.isEnabled(JsOptimizations.SLOT_ENVIRONMENTS), "slots listed");
                Check.isFalse(o.isEnabled(JsOptimizations.OBJECT_SHAPES), "shapes not listed");
                Check.isFalse(o.isEnabled(JsOptimizations.EXEC_TREE), "execution tree not listed");
                Check.equal("fast-paths,slots", o.toString(), "names in group order");
                Check.equal(o.getEnabled(), JsOptimizations.parse(o.toString()), "the text parses back");
            }
        });
        Check.equal(JsOptimizations.ALL, JsOptimizations.parse("fast-paths,slots,shapes,exec-tree,lazy-functions"), "all five names");
        Check.equal("shapes", JsOptimizations.name(JsOptimizations.OBJECT_SHAPES), "group name");
    }

    /**
     * Unknown names are an error instead of a silently different setting.
     * <p>
     * 모르는 이름은 조용히 다른 설정이 되지 않고 오류가 된다.
     */
    public void testUnknownNamesAreRejected() {
        Check.throwsException(IllegalArgumentException.class, new Block() {
            public void run() {
                JsOptimizations.parse("fast-paths,turbo");
            }
        }, "unknown group name");
        Check.throwsException(IllegalArgumentException.class, new Block() {
            public void run() {
                JsOptimizations.parse("");
            }
        }, "empty text");
        Check.throwsException(IllegalArgumentException.class, new Block() {
            public void run() {
                JsOptimizations.parse(null);
            }
        }, "null text");
        Check.throwsException(IllegalArgumentException.class, new Block() {
            public void run() {
                JsOptimizations.name(JsOptimizations.ALL);
            }
        }, "name of a combination");
        Check.throwsException(IllegalArgumentException.class, new Block() {
            public void run() {
                new JsRealm().getOptimizations().setEnabled(32, true);
            }
        }, "bit outside the groups");
        withProperty("everything", new Runnable() {
            public void run() {
                Check.throwsException(IllegalArgumentException.class, new Block() {
                    public void run() {
                        new JsRealm();
                    }
                }, "a realm cannot start with an unknown setting");
            }
        });
    }

    /**
     * Realms keep separate settings and a script gives the same result in both.
     * <p>
     * realm 은 설정을 따로 가지며 스크립트는 두 설정에서 같은 결과를 낸다.
     */
    public void testRealmsAreIndependentAndAgree() {
        JsRealm on = JsRealm.create();
        JsRealm off = JsRealm.create();
        on.getOptimizations().setEnabled(JsOptimizations.ALL, true);
        off.getOptimizations().setEnabled(JsOptimizations.ALL, false);
        Check.equal(JsOptimizations.ALL, on.getOptimizations().getEnabled(), "first realm has every group");
        Check.equal(0, off.getOptimizations().getEnabled(), "second realm has none");
        off.getOptimizations().setEnabled(JsOptimizations.FAST_PATHS | JsOptimizations.EXEC_TREE, true);
        Check.equal("fast-paths,exec-tree", off.getOptimizations().toString(), "two groups turned on together");
        off.getOptimizations().setEnabled(JsOptimizations.ALL, false);
        String script = "var u = new Uint8Array(8); var o = { a: 1 }; var s = 0;"
                + "function f(a, b) { let t = a + b; return () => t * 2; }"
                + "for (let i = 0; i < 50; i++) { u[i & 7] = i; o.a += u[i & 7]; s += f(i, o.a)(); }"
                + "String([s, o.a, u.length, Object.keys(o)])";
        Check.equal(Ops.toString(on.evaluateScript(script, "agree.js")), Ops.toString(off.evaluateScript(script, "agree.js")),
                "same result in both settings");
    }
}
