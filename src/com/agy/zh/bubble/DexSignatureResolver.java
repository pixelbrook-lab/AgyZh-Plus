package com.agy.zh.bubble;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 零硬编码混淆类名的 Antigravity DEX 特征解析器。
 * 锚定公开类名 ConversationBubbleActivity、ComposeView 及 Kotlin data class 不可混淆的 toString() 常量，
 * 自动定位原生 ConversationScreen / ConversationFiles / WorkspaceFile / TurnDiff / Theme / CompositionLocalProvider。
 */
public final class DexSignatureResolver {
    private static final String SCHEMA_VERSION = "2";
    private static final String BUBBLE_ACTIVITY_DESC =
            "Lcom/google/android/apps/antigravity/mobile/ConversationBubbleActivity;";
    private static final String STRING_DESC = "Ljava/lang/String;";
    private static final String BUNDLE_DESC = "Landroid/os/Bundle;";

    public static final class Resolved {
        public long appVersionCode;
        public String bubbleContentMethod;
        public String composerClass;
        public String accountScopeClass;
        public String providerClass;
        public String providerMethod;
        public String providedValueClass;
        public String composableLambdaClass;
        public String appThemeClass;
        public String appThemeMethod;
        public String func0Class;
        public String func1Class;
        public String func2Class;
        public String modifierClass;
        public String unitClass;
        public String unitField;

        public String convScreenClass;
        public String convScreenMethod;
        public int convScreenParamCount;
        public int convScreenReviewVmIdx = -1;

        public String filesScreenClass;
        public String filesScreenMethod;
        public int filesScreenParamCount;

        public String wsFileScreenClass;
        public String wsFileScreenMethod;
        public int wsFileScreenParamCount;
        public String wsFileWakeEnumClass;
        public String reviewVmClass;
        public int wsFileTitleIdx = -1;
        public int wsFileWakeEnumIdx = -1;
        public int wsFileReviewVmIdx = -1;
        public int wsFileTailCallbackIdx = -1;
        public int wsFileComposerIdx = -1;

        public String turnDiffScreenClass;
        public String turnDiffScreenMethod;
        public int turnDiffScreenParamCount;

        public boolean isCoreReady() {
            return notEmpty(bubbleContentMethod)
                    && notEmpty(composerClass)
                    && notEmpty(providerClass) && notEmpty(providerMethod)
                    && notEmpty(composableLambdaClass)
                    && notEmpty(appThemeClass) && notEmpty(appThemeMethod)
                    && notEmpty(func0Class) && notEmpty(func2Class)
                    && notEmpty(convScreenClass) && notEmpty(convScreenMethod)
                    && (hasFilesScreen() || hasWsFileScreen());
        }

        public boolean hasFilesScreen() {
            return notEmpty(filesScreenClass) && notEmpty(filesScreenMethod);
        }

        public boolean hasWsFileScreen() {
            return notEmpty(wsFileScreenClass) && notEmpty(wsFileScreenMethod)
                    && notEmpty(wsFileWakeEnumClass) && wsFileComposerIdx >= 0;
        }

        public boolean hasTurnDiffScreen() {
            return notEmpty(turnDiffScreenClass) && notEmpty(turnDiffScreenMethod)
                    && notEmpty(func1Class) && notEmpty(modifierClass);
        }

        public Properties toProperties() {
            Properties p = new Properties();
            p.setProperty("schema", SCHEMA_VERSION);
            p.setProperty("appVersionCode", String.valueOf(appVersionCode));
            put(p, "bubbleContentMethod", bubbleContentMethod);
            put(p, "composerClass", composerClass);
            put(p, "accountScopeClass", accountScopeClass);
            put(p, "providerClass", providerClass);
            put(p, "providerMethod", providerMethod);
            put(p, "providedValueClass", providedValueClass);
            put(p, "composableLambdaClass", composableLambdaClass);
            put(p, "appThemeClass", appThemeClass);
            put(p, "appThemeMethod", appThemeMethod);
            put(p, "func0Class", func0Class);
            put(p, "func1Class", func1Class);
            put(p, "func2Class", func2Class);
            put(p, "modifierClass", modifierClass);
            put(p, "unitClass", unitClass);
            put(p, "unitField", unitField);
            put(p, "convScreenClass", convScreenClass);
            put(p, "convScreenMethod", convScreenMethod);
            p.setProperty("convScreenParamCount", String.valueOf(convScreenParamCount));
            p.setProperty("convScreenReviewVmIdx", String.valueOf(convScreenReviewVmIdx));
            put(p, "filesScreenClass", filesScreenClass);
            put(p, "filesScreenMethod", filesScreenMethod);
            p.setProperty("filesScreenParamCount", String.valueOf(filesScreenParamCount));
            put(p, "wsFileScreenClass", wsFileScreenClass);
            put(p, "wsFileScreenMethod", wsFileScreenMethod);
            p.setProperty("wsFileScreenParamCount", String.valueOf(wsFileScreenParamCount));
            put(p, "wsFileWakeEnumClass", wsFileWakeEnumClass);
            put(p, "reviewVmClass", reviewVmClass);
            p.setProperty("wsFileTitleIdx", String.valueOf(wsFileTitleIdx));
            p.setProperty("wsFileWakeEnumIdx", String.valueOf(wsFileWakeEnumIdx));
            p.setProperty("wsFileReviewVmIdx", String.valueOf(wsFileReviewVmIdx));
            p.setProperty("wsFileTailCallbackIdx", String.valueOf(wsFileTailCallbackIdx));
            p.setProperty("wsFileComposerIdx", String.valueOf(wsFileComposerIdx));
            put(p, "turnDiffScreenClass", turnDiffScreenClass);
            put(p, "turnDiffScreenMethod", turnDiffScreenMethod);
            p.setProperty("turnDiffScreenParamCount", String.valueOf(turnDiffScreenParamCount));
            return p;
        }

        public static Resolved fromProperties(Properties p, long expectedVer) {
            if (p == null || !SCHEMA_VERSION.equals(p.getProperty("schema"))) return null;
            if (!String.valueOf(expectedVer).equals(p.getProperty("appVersionCode"))) return null;
            Resolved r = new Resolved();
            r.appVersionCode = expectedVer;
            r.bubbleContentMethod = p.getProperty("bubbleContentMethod");
            r.composerClass = p.getProperty("composerClass");
            r.accountScopeClass = p.getProperty("accountScopeClass");
            r.providerClass = p.getProperty("providerClass");
            r.providerMethod = p.getProperty("providerMethod");
            r.providedValueClass = p.getProperty("providedValueClass");
            r.composableLambdaClass = p.getProperty("composableLambdaClass");
            r.appThemeClass = p.getProperty("appThemeClass");
            r.appThemeMethod = p.getProperty("appThemeMethod");
            r.func0Class = p.getProperty("func0Class");
            r.func1Class = p.getProperty("func1Class");
            r.func2Class = p.getProperty("func2Class");
            r.modifierClass = p.getProperty("modifierClass");
            r.unitClass = p.getProperty("unitClass");
            r.unitField = p.getProperty("unitField");
            r.convScreenClass = p.getProperty("convScreenClass");
            r.convScreenMethod = p.getProperty("convScreenMethod");
            r.convScreenParamCount = parseInt(p.getProperty("convScreenParamCount"), 0);
            r.convScreenReviewVmIdx = parseInt(p.getProperty("convScreenReviewVmIdx"), -1);
            r.filesScreenClass = p.getProperty("filesScreenClass");
            r.filesScreenMethod = p.getProperty("filesScreenMethod");
            r.filesScreenParamCount = parseInt(p.getProperty("filesScreenParamCount"), 0);
            r.wsFileScreenClass = p.getProperty("wsFileScreenClass");
            r.wsFileScreenMethod = p.getProperty("wsFileScreenMethod");
            r.wsFileScreenParamCount = parseInt(p.getProperty("wsFileScreenParamCount"), 0);
            r.wsFileWakeEnumClass = p.getProperty("wsFileWakeEnumClass");
            r.reviewVmClass = p.getProperty("reviewVmClass");
            r.wsFileTitleIdx = parseInt(p.getProperty("wsFileTitleIdx"), -1);
            r.wsFileWakeEnumIdx = parseInt(p.getProperty("wsFileWakeEnumIdx"), -1);
            r.wsFileReviewVmIdx = parseInt(p.getProperty("wsFileReviewVmIdx"), -1);
            r.wsFileTailCallbackIdx = parseInt(p.getProperty("wsFileTailCallbackIdx"), -1);
            r.wsFileComposerIdx = parseInt(p.getProperty("wsFileComposerIdx"), -1);
            r.turnDiffScreenClass = p.getProperty("turnDiffScreenClass");
            r.turnDiffScreenMethod = p.getProperty("turnDiffScreenMethod");
            r.turnDiffScreenParamCount = parseInt(p.getProperty("turnDiffScreenParamCount"), 0);
            return r.isCoreReady() ? r : null;
        }

        private static void put(Properties p, String k, String v) {
            if (v != null && !v.isEmpty()) p.setProperty(k, v);
        }

        private static int parseInt(String s, int def) {
            if (s == null) return def;
            try { return Integer.parseInt(s); } catch (Throwable ignored) { return def; }
        }

        private static boolean notEmpty(String s) {
            return s != null && !s.isEmpty();
        }

        @Override
        public String toString() {
            return "Resolved{ver=" + appVersionCode
                    + ", bubbleC=" + bubbleContentMethod
                    + ", composer=" + composerClass
                    + ", provider=" + providerClass + "." + providerMethod
                    + ", theme=" + appThemeClass + "." + appThemeMethod
                    + ", lambda=" + composableLambdaClass
                    + ", unit=" + unitClass + "." + unitField
                    + ", conv=" + convScreenClass + "." + convScreenMethod + "(" + convScreenParamCount + ",revIdx=" + convScreenReviewVmIdx + ")"
                    + ", files=" + filesScreenClass + "." + filesScreenMethod + "(" + filesScreenParamCount + ")"
                    + ", wsFile=" + wsFileScreenClass + "." + wsFileScreenMethod + "(" + wsFileScreenParamCount + ",enum=" + wsFileWakeEnumClass + ",revVm=" + reviewVmClass + ")"
                    + ", diff=" + turnDiffScreenClass + "." + turnDiffScreenMethod + "(" + turnDiffScreenParamCount + ")"
                    + "}";
        }
    }

    public static Resolved resolveWithCache(List<String> apkPaths, long appVersionCode, File cacheFile) {
        if (cacheFile != null && cacheFile.isFile()) {
            try (FileInputStream fis = new FileInputStream(cacheFile)) {
                Properties p = new Properties();
                p.load(fis);
                Resolved cached = Resolved.fromProperties(p, appVersionCode);
                if (cached != null) return cached;
            } catch (Throwable ignored) {}
        }
        Resolved resolved = resolveFromApks(apkPaths, appVersionCode);
        if (resolved != null && resolved.isCoreReady() && cacheFile != null) {
            try {
                File parent = cacheFile.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                File tmp = new File(cacheFile.getParentFile(), cacheFile.getName() + ".tmp");
                try (FileOutputStream fos = new FileOutputStream(tmp)) {
                    resolved.toProperties().store(fos, "AgyZh Plus resolved signatures");
                }
                if (!tmp.renameTo(cacheFile)) {
                    try (FileOutputStream fos = new FileOutputStream(cacheFile)) {
                        resolved.toProperties().store(fos, "AgyZh Plus resolved signatures");
                    }
                    tmp.delete();
                }
            } catch (Throwable ignored) {}
        }
        return resolved;
    }

    public static Resolved resolveFromApks(List<String> apkPaths, long appVersionCode) {
        if (apkPaths == null || apkPaths.isEmpty()) return null;
        for (String apkPath : apkPaths) {
            if (apkPath == null) continue;
            File f = new File(apkPath);
            if (!f.isFile()) continue;
            try (ZipFile zf = new ZipFile(f)) {
                Enumeration<? extends ZipEntry> entries = zf.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry ze = entries.nextElement();
                    String name = ze.getName();
                    if (!name.endsWith(".dex") || name.contains("/")) continue;
                    byte[] dexBytes = readAll(zf.getInputStream(ze));
                    DexReader dex = new DexReader(dexBytes);
                    if (dex.findTypeIndex(BUBBLE_ACTIVITY_DESC) < 0) continue;
                    Resolved r = resolveInDex(dex, appVersionCode);
                    if (r != null && r.isCoreReady()) return r;
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private static Resolved resolveInDex(DexReader dex, long appVersionCode) {
        int bubbleActType = dex.findTypeIndex(BUBBLE_ACTIVITY_DESC);
        if (bubbleActType < 0) return null;
        int bubbleDefIdx = dex.findClassDefIndex(bubbleActType);
        if (bubbleDefIdx < 0) return null;

        Resolved r = new Resolved();
        r.appVersionCode = appVersionCode;

        // 1. 解析 ConversationBubbleActivity 的 onCreate 和 6 参 @Composable 方法
        List<MethodCode> bubbleMethods = dex.readClassMethods(bubbleDefIdx);
        MethodCode mOnCreate = null;
        MethodCode mBubbleContent = null;
        String composerDesc = null;
        String accountScopeDesc = null;

        for (MethodCode mc : bubbleMethods) {
            String name = dex.methodName(mc.methodIdx);
            String[] params = dex.methodParamDescs(mc.methodIdx);
            String ret = dex.methodReturnDesc(mc.methodIdx);
            if ("onCreate".equals(name) && params.length == 1 && BUNDLE_DESC.equals(params[0])) {
                mOnCreate = mc;
            } else if ("V".equals(ret) && params.length == 6
                    && STRING_DESC.equals(params[0]) && STRING_DESC.equals(params[1]) && STRING_DESC.equals(params[2])
                    && "I".equals(params[5])
                    && params[3].startsWith("L") && params[4].startsWith("L")) {
                mBubbleContent = mc;
                accountScopeDesc = params[3];
                composerDesc = params[4];
                r.bubbleContentMethod = name;
                r.accountScopeClass = descToClass(accountScopeDesc);
                r.composerClass = descToClass(composerDesc);
            }
        }
        if (mOnCreate == null || mBubbleContent == null || composerDesc == null) return null;

        // 2. 从 onCreate 定位 ComposableLambdaImpl 与外层 Theme lambda 候选类
        CodeRefs onCreateRefs = dex.scanCode(mOnCreate.codeOff);
        String composableLambdaDesc = null;
        List<String> outerLambdaCandidates = new ArrayList<>();
        for (int mid : onCreateRefs.invokedMethods) {
            if ("<init>".equals(dex.methodName(mid))) {
                String[] ps = dex.methodParamDescs(mid);
                if (ps.length == 3 && "I".equals(ps[0]) && "Z".equals(ps[1]) && "Ljava/lang/Object;".equals(ps[2])) {
                    composableLambdaDesc = dex.methodClassDesc(mid);
                }
            }
        }
        for (int tid : onCreateRefs.newInstanceTypes) {
            String d = dex.typeDesc(tid);
            if (!d.equals(composableLambdaDesc) && !d.startsWith("Ljava/") && !d.startsWith("Landroid/")) {
                if (!outerLambdaCandidates.contains(d)) outerLambdaCandidates.add(d);
            }
        }
        if (composableLambdaDesc == null) return null;
        r.composableLambdaClass = descToClass(composableLambdaDesc);

        // 3. 从 6 参方法定位 CompositionLocalProvider 和气泡内层 lambda 候选类
        CodeRefs contentRefs = dex.scanCode(mBubbleContent.codeOff);
        String func2Desc = null;
        List<String> innerLambdaCandidates = new ArrayList<>();
        for (int mid : contentRefs.invokedMethods) {
            String[] ps = dex.methodParamDescs(mid);
            String ret = dex.methodReturnDesc(mid);
            if ("V".equals(ret) && ps.length == 4
                    && ps[0].startsWith("[L")
                    && ps[1].startsWith("L")
                    && composerDesc.equals(ps[2])
                    && "I".equals(ps[3])) {
                r.providerClass = descToClass(dex.methodClassDesc(mid));
                r.providerMethod = dex.methodName(mid);
                r.providedValueClass = descToClass(ps[0].substring(1));
                func2Desc = ps[1];
                r.func2Class = descToClass(func2Desc);
            } else if ("<init>".equals(dex.methodName(mid)) && ps.length >= 4) {
                boolean hasBubbleAct = false;
                boolean hasScope = false;
                for (String p : ps) {
                    if (BUBBLE_ACTIVITY_DESC.equals(p)) hasBubbleAct = true;
                    if (accountScopeDesc.equals(p)) hasScope = true;
                }
                if (hasBubbleAct && hasScope) {
                    String cand = dex.methodClassDesc(mid);
                    if (!innerLambdaCandidates.contains(cand)) innerLambdaCandidates.add(cand);
                }
            }
        }
        if (func2Desc == null || innerLambdaCandidates.isEmpty()) return null;

        // 4. 从外层 lambda 候选中定位 AppTheme (boolean, Function2, Composer, int, int) -> void
        for (String outerLambdaDesc : outerLambdaCandidates) {
            int outerDef = dex.findClassDefIndex(dex.findTypeIndex(outerLambdaDesc));
            if (outerDef < 0) continue;
            for (MethodCode mc : dex.readClassMethods(outerDef)) {
                CodeRefs refs = dex.scanCode(mc.codeOff);
                for (int mid : refs.invokedMethods) {
                    String[] ps = dex.methodParamDescs(mid);
                    if ("V".equals(dex.methodReturnDesc(mid))
                            && ps.length == 5
                            && "Z".equals(ps[0])
                            && func2Desc.equals(ps[1])
                            && composerDesc.equals(ps[2])
                            && "I".equals(ps[3]) && "I".equals(ps[4])) {
                        r.appThemeClass = descToClass(dex.methodClassDesc(mid));
                        r.appThemeMethod = dex.methodName(mid);
                        break;
                    }
                }
                if (r.appThemeClass != null) break;
            }
            if (r.appThemeClass != null) break;
        }

        // 5. 从气泡内层 lambda 候选中定位 ConversationScreen 及 Unit 单例
        String[] convScreenParams = null;
        for (String innerLambdaDesc : innerLambdaCandidates) {
            int innerDef = dex.findClassDefIndex(dex.findTypeIndex(innerLambdaDesc));
            if (innerDef < 0) continue;
            for (MethodCode mc : dex.readClassMethods(innerDef)) {
                CodeRefs refs = dex.scanCode(mc.codeOff);
                if (convScreenParams == null) {
                    for (int mid : refs.invokedMethods) {
                        String[] ps = dex.methodParamDescs(mid);
                        if ("V".equals(dex.methodReturnDesc(mid)) && ps.length >= 20
                                && STRING_DESC.equals(ps[0])
                                && ps[1].startsWith("L")
                                && func2Desc.equals(ps[2]) && func2Desc.equals(ps[3])
                                && ps[1].equals(ps[4])
                                && ps[5].startsWith("L")
                                && ps[6].startsWith("L")) {
                            boolean hasComposer = false;
                            for (String p : ps) {
                                if (composerDesc.equals(p)) { hasComposer = true; break; }
                            }
                            if (hasComposer) {
                                r.convScreenClass = descToClass(dex.methodClassDesc(mid));
                                r.convScreenMethod = dex.methodName(mid);
                                r.convScreenParamCount = ps.length;
                                r.func0Class = descToClass(ps[1]);
                                r.func1Class = descToClass(ps[5]);
                                r.modifierClass = descToClass(ps[6]);
                                convScreenParams = ps;
                                break;
                            }
                        }
                    }
                }
                if (r.unitClass == null) {
                    for (int fid : refs.sgetFields) {
                        String fClass = dex.fieldClassDesc(fid);
                        String fType = dex.fieldTypeDesc(fid);
                        if (fClass.equals(fType) && isKotlinUnitClass(dex, fClass)) {
                            r.unitClass = descToClass(fClass);
                            r.unitField = dex.fieldName(fid);
                            break;
                        }
                    }
                }
                if (convScreenParams != null && r.unitClass != null) break;
            }
            if (convScreenParams != null && r.unitClass != null) break;
        }
        if (convScreenParams == null) return null;
        String func0Desc = classToDesc(r.func0Class);
        String modifierDesc = classToDesc(r.modifierClass);

        // 6. 通过 Kotlin data class toString() 不可混淆常量定位 3 个路由类型
        int strFiles = dex.findStringByPrefix("ConversationFiles(conversationId=");
        int strWsFile = dex.findStringByPrefix("WorkspaceFile(conversationId=");
        int strDiff = dex.findStringByPrefix("TurnDiff(conversationId=");

        int routeFilesType = -1;
        int routeWsFileType = -1;
        int routeDiffType = -1;

        for (int i = 0; i < dex.classDefsSize; i++) {
            int cType = dex.classDefTypeIdx(i);
            String desc = dex.typeDesc(cType);
            // 跳过 SavedDestination$* 持久化类，只取内部路由 data class
            if (desc.contains("SavedDestination")) continue;
            if (dex.classHasString(i, strFiles)) routeFilesType = cType;
            if (dex.classHasString(i, strWsFile)) routeWsFileType = cType;
            if (dex.classHasString(i, strDiff)) routeDiffType = cType;
            if (routeFilesType >= 0 && routeWsFileType >= 0 && routeDiffType >= 0) break;
        }

        // 7. 扫描 check-cast 命中这 3 个路由类型的调用方，定位官方原生 3 大页面 Composable
        Set<Integer> routeTypes = new HashSet<>();
        if (routeFilesType >= 0) routeTypes.add(routeFilesType);
        if (routeWsFileType >= 0) routeTypes.add(routeWsFileType);
        if (routeDiffType >= 0) routeTypes.add(routeDiffType);

        if (!routeTypes.isEmpty()) {
            for (int i = 0; i < dex.classDefsSize; i++) {
                if (r.hasFilesScreen() && r.hasWsFileScreen() && r.hasTurnDiffScreen()) break;
                List<MethodCode> mcs = dex.readClassMethods(i);
                for (MethodCode mc : mcs) {
                    if (mc.codeOff == 0) continue;
                    CodeRefs refs = dex.scanCode(mc.codeOff);
                    boolean hitFiles = routeFilesType >= 0 && refs.castTypes.contains(routeFilesType);
                    boolean hitWs = routeWsFileType >= 0 && refs.castTypes.contains(routeWsFileType);
                    boolean hitDiff = routeDiffType >= 0 && refs.castTypes.contains(routeDiffType);
                    if (!hitFiles && !hitWs && !hitDiff) continue;

                    for (int mid : refs.invokedMethods) {
                        if (!"V".equals(dex.methodReturnDesc(mid))) continue;
                        String[] ps = dex.methodParamDescs(mid);

                        // ConversationFiles: (String, Func2, Func0, Modifier, ?, ?, Composer, int) -> void
                        if (hitFiles && !r.hasFilesScreen() && ps.length == 8
                                && STRING_DESC.equals(ps[0])
                                && func2Desc.equals(ps[1])
                                && func0Desc.equals(ps[2])
                                && modifierDesc.equals(ps[3])
                                && composerDesc.equals(ps[6])
                                && "I".equals(ps[7])) {
                            r.filesScreenClass = descToClass(dex.methodClassDesc(mid));
                            r.filesScreenMethod = dex.methodName(mid);
                            r.filesScreenParamCount = ps.length;
                        }

                        // WorkspaceFile: (String, String, Func0, Func2, Z, Modifier, String, Enum, ?, ReviewVm, Func0, Composer, I, I) -> void
                        if (hitWs && !r.hasWsFileScreen() && ps.length >= 12
                                && STRING_DESC.equals(ps[0])
                                && STRING_DESC.equals(ps[1])
                                && func0Desc.equals(ps[2])
                                && func2Desc.equals(ps[3])
                                && "Z".equals(ps[4])
                                && modifierDesc.equals(ps[5])) {
                            int compIdx = -1;
                            for (int k = 6; k < ps.length; k++) {
                                if (composerDesc.equals(ps[k])) { compIdx = k; break; }
                            }
                            if (compIdx >= 8) {
                                r.wsFileScreenClass = descToClass(dex.methodClassDesc(mid));
                                r.wsFileScreenMethod = dex.methodName(mid);
                                r.wsFileScreenParamCount = ps.length;
                                r.wsFileComposerIdx = compIdx;
                                // 自动映射各个语义槽位
                                for (int k = 6; k < compIdx; k++) {
                                    String d = ps[k];
                                    if (STRING_DESC.equals(d) && r.wsFileTitleIdx < 0) {
                                        r.wsFileTitleIdx = k;
                                    } else if (func0Desc.equals(d)) {
                                        r.wsFileTailCallbackIdx = k;
                                    } else if (r.wsFileWakeEnumIdx < 0 && dex.isEnumType(d)) {
                                        r.wsFileWakeEnumIdx = k;
                                        r.wsFileWakeEnumClass = descToClass(d);
                                    } else if (r.wsFileReviewVmIdx < 0 && indexOf(convScreenParams, d) >= 0
                                            && !STRING_DESC.equals(d) && !modifierDesc.equals(d)
                                            && !func0Desc.equals(d) && !func2Desc.equals(d)) {
                                        r.wsFileReviewVmIdx = k;
                                        r.reviewVmClass = descToClass(d);
                                        r.convScreenReviewVmIdx = indexOf(convScreenParams, d);
                                    }
                                }
                            }
                        }

                        // TurnDiff: (String, I, Func0, Func2, Modifier, Composer, I) -> void
                        if (hitDiff && !r.hasTurnDiffScreen() && ps.length == 7
                                && STRING_DESC.equals(ps[0])
                                && "I".equals(ps[1])
                                && func0Desc.equals(ps[2])
                                && func2Desc.equals(ps[3])
                                && modifierDesc.equals(ps[4])
                                && composerDesc.equals(ps[5])
                                && "I".equals(ps[6])) {
                            r.turnDiffScreenClass = descToClass(dex.methodClassDesc(mid));
                            r.turnDiffScreenMethod = dex.methodName(mid);
                            r.turnDiffScreenParamCount = ps.length;
                        }
                    }
                }
            }
        }
        return r;
    }

    private static boolean isKotlinUnitClass(DexReader dex, String classDesc) {
        int unitStrIdx = dex.findStringExact("kotlin.Unit");
        if (unitStrIdx < 0) return false;
        int tid = dex.findTypeIndex(classDesc);
        if (tid < 0) return false;
        int defIdx = dex.findClassDefIndex(tid);
        return defIdx >= 0 && dex.classHasString(defIdx, unitStrIdx);
    }

    private static int indexOf(String[] arr, String target) {
        if (arr == null || target == null) return -1;
        for (int i = 0; i < arr.length; i++) {
            if (target.equals(arr[i])) return i;
        }
        return -1;
    }

    private static String descToClass(String desc) {
        if (desc == null || desc.length() < 3 || desc.charAt(0) != 'L') return desc;
        return desc.substring(1, desc.length() - 1).replace('/', '.');
    }

    private static String classToDesc(String cls) {
        if (cls == null) return null;
        return "L" + cls.replace('.', '/') + ";";
    }

    private static byte[] readAll(InputStream in) throws IOException {
        try (InputStream is = in; ByteArrayOutputStream bos = new ByteArrayOutputStream(65536)) {
            byte[] buf = new byte[32768];
            int n;
            while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toByteArray();
        }
    }

    // ==================== 轻量 DEX 二进制读取器 ====================

    private static final class MethodCode {
        final int methodIdx;
        final int codeOff;
        MethodCode(int methodIdx, int codeOff) {
            this.methodIdx = methodIdx;
            this.codeOff = codeOff;
        }
    }

    private static final class CodeRefs {
        final List<Integer> invokedMethods = new ArrayList<>();
        final List<Integer> newInstanceTypes = new ArrayList<>();
        final Set<Integer> castTypes = new HashSet<>();
        final List<Integer> sgetFields = new ArrayList<>();
    }

    private static final class DexReader {
        private final byte[] data;
        private final int stringIdsSize, stringIdsOff;
        private final int typeIdsSize, typeIdsOff;
        private final int protoIdsSize, protoIdsOff;
        private final int fieldIdsSize, fieldIdsOff;
        private final int methodIdsSize, methodIdsOff;
        final int classDefsSize;
        private final int classDefsOff;
        private final Map<Integer, String> strCache = new HashMap<>();
        private final Map<Integer, String[]> protoParamCache = new HashMap<>();
        private int enumTypeIdx = -2;

        // Dalvik 256 条 opcode 指令长度表（单位：16-bit code unit）
        private static final byte[] INSN_LEN = new byte[256];
        static {
            Arrays.fill(INSN_LEN, (byte) 1);
            // 2-unit opcodes
            int[] len2 = {
                0x02, 0x05, 0x08, 0x13, 0x15, 0x16, 0x19, 0x1a, 0x1c, 0x1f, 0x20,
                0x22, 0x23, 0x29, 0x2d, 0x2e, 0x2f, 0x30, 0x31,
                0x32, 0x33, 0x34, 0x35, 0x36, 0x37, 0x38, 0x39, 0x3a, 0x3b, 0x3c, 0x3d,
                0x44, 0x45, 0x46, 0x47, 0x48, 0x49, 0x4a, 0x4b, 0x4c, 0x4d, 0x4e, 0x4f, 0x50, 0x51,
                0x52, 0x53, 0x54, 0x55, 0x56, 0x57, 0x58, 0x59, 0x5a, 0x5b, 0x5c, 0x5d, 0x5e, 0x5f,
                0x60, 0x61, 0x62, 0x63, 0x64, 0x65, 0x66, 0x67, 0x68, 0x69, 0x6a, 0x6b, 0x6c, 0x6d,
                0x90, 0x91, 0x92, 0x93, 0x94, 0x95, 0x96, 0x97, 0x98, 0x99, 0x9a, 0x9b, 0x9c, 0x9d, 0x9e, 0x9f,
                0xa0, 0xa1, 0xa2, 0xa3, 0xa4, 0xa5, 0xa6, 0xa7, 0xa8, 0xa9, 0xaa, 0xab, 0xac, 0xad, 0xae, 0xaf,
                0xd0, 0xd1, 0xd2, 0xd3, 0xd4, 0xd5, 0xd6, 0xd7, 0xd8, 0xd9, 0xda, 0xdb, 0xdc, 0xdd, 0xde, 0xdf,
                0xe0, 0xe1, 0xe2, 0xfe, 0xff
            };
            for (int op : len2) INSN_LEN[op] = 2;
            // 3-unit opcodes
            int[] len3 = {
                0x03, 0x06, 0x09, 0x14, 0x17, 0x1b, 0x24, 0x25, 0x26, 0x2a, 0x2b, 0x2c,
                0x6e, 0x6f, 0x70, 0x71, 0x72, 0x74, 0x75, 0x76, 0x77, 0x78,
                0xfc, 0xfd
            };
            for (int op : len3) INSN_LEN[op] = 3;
            // 4-unit opcodes (invoke-polymorphic)
            INSN_LEN[0xfa] = 4;
            INSN_LEN[0xfb] = 4;
            // 5-unit opcode (const-wide)
            INSN_LEN[0x18] = 5;
        }

        DexReader(byte[] data) {
            this.data = data;
            this.stringIdsSize = u4(56);
            this.stringIdsOff = u4(60);
            this.typeIdsSize = u4(64);
            this.typeIdsOff = u4(68);
            this.protoIdsSize = u4(72);
            this.protoIdsOff = u4(76);
            this.fieldIdsSize = u4(80);
            this.fieldIdsOff = u4(84);
            this.methodIdsSize = u4(88);
            this.methodIdsOff = u4(92);
            this.classDefsSize = u4(96);
            this.classDefsOff = u4(100);
        }

        int u1(int off) { return data[off] & 0xFF; }
        int u2(int off) { return (data[off] & 0xFF) | ((data[off + 1] & 0xFF) << 8); }
        int u4(int off) {
            return (data[off] & 0xFF)
                    | ((data[off + 1] & 0xFF) << 8)
                    | ((data[off + 2] & 0xFF) << 16)
                    | ((data[off + 3] & 0xFF) << 24);
        }

        int[] readUleb128(int off) {
            int result = 0;
            int shift = 0;
            int cur;
            do {
                cur = data[off++] & 0xFF;
                result |= (cur & 0x7F) << shift;
                shift += 7;
            } while ((cur & 0x80) != 0);
            return new int[]{result, off};
        }

        String stringAt(int idx) {
            if (idx < 0 || idx >= stringIdsSize) return "";
            String cached = strCache.get(idx);
            if (cached != null) return cached;
            int off = u4(stringIdsOff + idx * 4);
            int[] uleb = readUleb128(off);
            int start = uleb[1];
            int end = start;
            while (end < data.length && data[end] != 0) end++;
            String s = new String(data, start, end - start, StandardCharsets.UTF_8);
            strCache.put(idx, s);
            return s;
        }

        int findStringExact(String target) {
            int lo = 0, hi = stringIdsSize - 1;
            while (lo <= hi) {
                int mid = (lo + hi) >>> 1;
                int cmp = stringAt(mid).compareTo(target);
                if (cmp == 0) return mid;
                if (cmp < 0) lo = mid + 1;
                else hi = mid - 1;
            }
            return -1;
        }

        int findStringByPrefix(String prefix) {
            int lo = 0, hi = stringIdsSize - 1;
            while (lo <= hi) {
                int mid = (lo + hi) >>> 1;
                if (stringAt(mid).compareTo(prefix) < 0) lo = mid + 1;
                else hi = mid - 1;
            }
            if (lo < stringIdsSize && stringAt(lo).startsWith(prefix)) return lo;
            return -1;
        }

        String typeDesc(int typeIdx) {
            if (typeIdx < 0 || typeIdx >= typeIdsSize) return "";
            return stringAt(u4(typeIdsOff + typeIdx * 4));
        }

        int findTypeIndex(String desc) {
            int sIdx = findStringExact(desc);
            if (sIdx < 0) return -1;
            int lo = 0, hi = typeIdsSize - 1;
            while (lo <= hi) {
                int mid = (lo + hi) >>> 1;
                int v = u4(typeIdsOff + mid * 4);
                if (v == sIdx) return mid;
                if (v < sIdx) lo = mid + 1;
                else hi = mid - 1;
            }
            return -1;
        }

        int classDefTypeIdx(int defIdx) {
            return u4(classDefsOff + defIdx * 32);
        }

        int classDefSuperIdx(int defIdx) {
            return u4(classDefsOff + defIdx * 32 + 8);
        }

        int findClassDefIndex(int typeIdx) {
            if (typeIdx < 0) return -1;
            for (int i = 0; i < classDefsSize; i++) {
                if (classDefTypeIdx(i) == typeIdx) return i;
            }
            return -1;
        }

        boolean isEnumType(String desc) {
            if (enumTypeIdx == -2) enumTypeIdx = findTypeIndex("Ljava/lang/Enum;");
            if (enumTypeIdx < 0) return false;
            int tid = findTypeIndex(desc);
            int def = findClassDefIndex(tid);
            return def >= 0 && classDefSuperIdx(def) == enumTypeIdx;
        }

        String methodClassDesc(int methodIdx) {
            return typeDesc(u2(methodIdsOff + methodIdx * 8));
        }

        String methodName(int methodIdx) {
            return stringAt(u4(methodIdsOff + methodIdx * 8 + 4));
        }

        String methodReturnDesc(int methodIdx) {
            int protoIdx = u2(methodIdsOff + methodIdx * 8 + 2);
            return typeDesc(u4(protoIdsOff + protoIdx * 12 + 4));
        }

        String[] methodParamDescs(int methodIdx) {
            int protoIdx = u2(methodIdsOff + methodIdx * 8 + 2);
            String[] cached = protoParamCache.get(protoIdx);
            if (cached != null) return cached;
            int paramsOff = u4(protoIdsOff + protoIdx * 12 + 8);
            if (paramsOff == 0) {
                String[] empty = new String[0];
                protoParamCache.put(protoIdx, empty);
                return empty;
            }
            int size = u4(paramsOff);
            String[] res = new String[size];
            for (int i = 0; i < size; i++) {
                res[i] = typeDesc(u2(paramsOff + 4 + i * 2));
            }
            protoParamCache.put(protoIdx, res);
            return res;
        }

        String fieldClassDesc(int fieldIdx) {
            return typeDesc(u2(fieldIdsOff + fieldIdx * 8));
        }

        String fieldTypeDesc(int fieldIdx) {
            return typeDesc(u2(fieldIdsOff + fieldIdx * 8 + 2));
        }

        String fieldName(int fieldIdx) {
            return stringAt(u4(fieldIdsOff + fieldIdx * 8 + 4));
        }

        List<MethodCode> readClassMethods(int defIdx) {
            List<MethodCode> out = new ArrayList<>();
            int classDataOff = u4(classDefsOff + defIdx * 32 + 24);
            if (classDataOff == 0) return out;
            int off = classDataOff;
            int[] t;
            t = readUleb128(off); int staticFields = t[0]; off = t[1];
            t = readUleb128(off); int instFields = t[0]; off = t[1];
            t = readUleb128(off); int directMethods = t[0]; off = t[1];
            t = readUleb128(off); int virtualMethods = t[0]; off = t[1];

            for (int i = 0; i < staticFields + instFields; i++) {
                off = readUleb128(off)[1];
                off = readUleb128(off)[1];
            }
            int methodIdx = 0;
            for (int i = 0; i < directMethods; i++) {
                t = readUleb128(off); methodIdx += t[0]; off = t[1];
                off = readUleb128(off)[1];
                t = readUleb128(off); int codeOff = t[0]; off = t[1];
                if (codeOff != 0) out.add(new MethodCode(methodIdx, codeOff));
            }
            methodIdx = 0;
            for (int i = 0; i < virtualMethods; i++) {
                t = readUleb128(off); methodIdx += t[0]; off = t[1];
                off = readUleb128(off)[1];
                t = readUleb128(off); int codeOff = t[0]; off = t[1];
                if (codeOff != 0) out.add(new MethodCode(methodIdx, codeOff));
            }
            return out;
        }

        boolean classHasString(int defIdx, int targetStrIdx) {
            if (targetStrIdx < 0) return false;
            List<MethodCode> mcs = readClassMethods(defIdx);
            for (MethodCode mc : mcs) {
                int insnsSize = u4(mc.codeOff + 12);
                int base = mc.codeOff + 16;
                int pc = 0;
                while (pc < insnsSize) {
                    int unit = u2(base + pc * 2);
                    int op = unit & 0xFF;
                    if (op == 0x00 && unit != 0x0000) {
                        pc += payloadLength(unit, base, pc);
                        continue;
                    }
                    if (op == 0x1a) {
                        if (u2(base + (pc + 1) * 2) == targetStrIdx) return true;
                    } else if (op == 0x1b) {
                        if (u4(base + (pc + 1) * 2) == targetStrIdx) return true;
                    }
                    pc += INSN_LEN[op];
                }
            }
            return false;
        }

        CodeRefs scanCode(int codeOff) {
            CodeRefs refs = new CodeRefs();
            if (codeOff == 0) return refs;
            int insnsSize = u4(codeOff + 12);
            int base = codeOff + 16;
            int pc = 0;
            while (pc < insnsSize) {
                int unit = u2(base + pc * 2);
                int op = unit & 0xFF;
                if (op == 0x00 && unit != 0x0000) {
                    pc += payloadLength(unit, base, pc);
                    continue;
                }
                if ((op >= 0x6e && op <= 0x72) || (op >= 0x74 && op <= 0x78)) {
                    refs.invokedMethods.add(u2(base + (pc + 1) * 2));
                } else if (op == 0x22) {
                    refs.newInstanceTypes.add(u2(base + (pc + 1) * 2));
                } else if (op == 0x1f) {
                    refs.castTypes.add(u2(base + (pc + 1) * 2));
                } else if (op == 0x62) {
                    refs.sgetFields.add(u2(base + (pc + 1) * 2));
                }
                pc += INSN_LEN[op];
            }
            return refs;
        }

        private int payloadLength(int ident, int base, int pc) {
            if (ident == 0x0100) { // packed-switch-payload
                int size = u2(base + (pc + 1) * 2);
                return 4 + size * 2;
            }
            if (ident == 0x0200) { // sparse-switch-payload
                int size = u2(base + (pc + 1) * 2);
                return 2 + size * 4;
            }
            if (ident == 0x0300) { // fill-array-data-payload
                int elemWidth = u2(base + (pc + 1) * 2);
                int size = u4(base + (pc + 2) * 2);
                return 4 + ((size * elemWidth + 1) >>> 1);
            }
            return 1;
        }
    }

    /** 本机快速自测入口（不依赖 Android Runtime）。 */
    public static void main(String[] args) {
        if (args.length < 1) {
            System.out.println("Usage: DexSignatureResolver <apkPath>");
            return;
        }
        long t0 = System.currentTimeMillis();
        Resolved r = resolveFromApks(Arrays.asList(args), 1000000144L);
        long dt = System.currentTimeMillis() - t0;
        System.out.println("Elapsed: " + dt + " ms");
        System.out.println("Ready: " + (r != null && r.isCoreReady()));
        System.out.println(r);
    }
}
