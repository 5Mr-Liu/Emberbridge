package emberbridge.patch.forge2864;

import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;
import java.util.Map;
import java.util.Set;

public final class ForgePatches implements ClassFileTransformer {
    private final ClassLoader launchLoader;

    private final boolean dedicated;
    private final boolean stateTableBuild = Boolean.parseBoolean(System.getProperty("emberbridge.stateTableBuild", "true"));
    private final boolean sharedStates = Boolean.parseBoolean(System.getProperty("emberbridge.sharedStates", "true"));
    private final boolean batchResources = Boolean.parseBoolean(System.getProperty("emberbridge.batchResources", "true"));
    private final boolean listenerCache = Boolean.parseBoolean(System.getProperty("emberbridge.listenerCache", "true"));

    public ForgePatches(ClassLoader launchLoader, boolean dedicated) {
        this.launchLoader = launchLoader;
        this.dedicated = dedicated;
    }

    @Override
    public byte[] transform(Module module, ClassLoader loader, String name, Class<?> current,
                            ProtectionDomain domain, byte[] bytes) {
        if (name == null || loader == null || (loader != launchLoader && loader.getClass().getClassLoader() != launchLoader)) {
            return null;
        }
        Map<String, Set<Module>> opens = switch (name) {
            case "mirror/normalasm/NormalReflector" -> Map.of("java.lang", Set.of(module), "java.security", Set.of(module));
            case "com/cleanroommc/configanytime/ConfigAnytime",
                    "net/ilexiconn/llibrary/server/asm/writer/ClassHierarchy" -> Map.of("java.lang", Set.of(module));
            case "com/google/gson/internal/bind/ReflectiveTypeAdapterFactory" -> Map.of("java.text", Set.of(module));
            default -> null;
        };
        if (opens != null) {
            emberbridge.agent.EmberAgent.instrumentation.redefineModule(Object.class.getModule(), Set.of(),
                    Map.of(), opens, Set.of(), Map.of());
        }
        ClassTransform patch = switch (name) {
            case "com/pg85/otg/generator/biome/layers/LayerFromImage$Image" -> body("sha256", (c, e) -> {
                if (e instanceof InvokeInstruction i && i.owner().asInternalName().equals("javax/xml/bind/DatatypeConverter")
                        && i.name().equalsString("printHexBinary")) {
                    ClassDesc hex = ClassDesc.of("java.util.HexFormat");
                    c.invokestatic(hex, "of", MethodTypeDesc.of(hex)).swap()
                            .invokevirtual(hex, "formatHex", MethodTypeDesc.ofDescriptor("([B)Ljava/lang/String;"));
                } else c.with(e);
            });
            case "com/pg85/otg/forge/events/client/ClientFogHandler" ->
                    ClassTransform.transformingMethodBodies(m -> m.methodName().equalsString("getBiomeConfig")
                            && m.methodType().equalsString("(Lcom/pg85/otg/forge/world/ForgeWorld;IILnet/minecraft/util/math/BlockPos$MutableBlockPos;Z[Lcom/pg85/otg/configuration/biome/BiomeConfig;)Lcom/pg85/otg/configuration/biome/BiomeConfig;"),
                            DregoraPatches::clientFogBiome);
            case "com/fantasticsource/tools/ReflectionTool" -> (builder, e) -> {
                if (e instanceof MethodModel m && m.methodName().equalsString("getField")) {
                    builder.transformMethod(m, MethodTransform.transformingCode(
                            CodeTransform.ofStateful(MixinBooterPatch.SkipFinalModifierEdit::new)));
                } else if (e instanceof MethodModel m && m.methodName().equalsString("set")) {
                    builder.transformMethod(m, MethodTransform.transformingCode(LegacyMods::setField));
                } else builder.with(e);
            };
            case "funwayguy/epicsiegemod/handlers/MainHandler",
                    "funwayguy/epicsiegemod/handlers/entities/CreeperHandler" ->
                    body("<clinit>", CodeTransform.ofStateful(DregoraPatches.EpicSiegeFields::new));
            case "youyihj/zenutils/Reference" -> body("<clinit>", (c, e) -> {
                if (e instanceof FieldInstruction i && i.name().equalsString("IS_CLEANROOM") && i.opcode() == Opcode.PUTSTATIC)
                    c.pop().iconst_0(); // EmberBridge runs the original LaunchWrapper.
                c.with(e);
            });
            case "youyihj/zenutils/impl/util/LaunchClassLoaderBytesProvider" ->
                    body("<clinit>", CodeTransform.ofStateful(DregoraPatches.LaunchLookup::new));
            case "mirror/normalasm/core/NormalTransformer" -> body("removePackageField",
                    CodeTransform.ofStateful(DregoraPatches.DefinedPackages::new));
            case "mirror/normalasm/core/NormalLoadingPlugin" -> body("<init>", (c, e) -> {
                if (e instanceof InvokeInstruction i && i.owner().asInternalName().equals("mirror/normalasm/UnsafeNormal")
                        && i.name().equalsString("removeFMLSecurityManager")) return;
                c.with(e);
            });
            case "net/jan/moddirector/launchwrapper/forge/ForgeLateLoader" ->
                    body("reflectiveSetup", CodeTransform.ofStateful(DregoraPatches.ModDirectorLookup::new));
            case "org/spongepowered/asm/service/mojang/MixinServiceLaunchWrapper" ->
                    ClassTransform.transformingMethodBodies(m -> m.methodName().equalsString("getClassNode")
                            && m.methodType().equalsString("(Ljava/lang/String;[BI)Lorg/objectweb/asm/tree/ClassNode;"),
                            new DregoraPatches.MixinMetadata());
            case "com/cleanroommc/configanytime/ConfigAnytime", "youyihj/zenutils/impl/config/ConfigAnytimeAnytime" ->
                    body("<clinit>", CodeTransform.ofStateful(LegacyMods.ConfigManagerLookup::new));
            case "org/apache/commons/lang3/JavaVersion" -> body("get", new CodeTransform() {
                public void atStart(CodeBuilder code) {
                    ClassDesc version = ClassDesc.of("org.apache.commons.lang3.JavaVersion");
                    code.ldc("25").aload(0).invokevirtual(ClassDesc.of("java.lang.String"), "equals",
                            MethodTypeDesc.ofDescriptor("(Ljava/lang/Object;)Z"));
                    code.ifThen(b -> b.getstatic(version, "JAVA_RECENT", version).areturn());
                }
                public void accept(CodeBuilder code, CodeElement e) { code.with(e); }
            });
            case "zone/rong/mixinbooter/MixinBooterPlugin" -> MixinBooterPatch::plugin;
            case "zone/rong/mixinbooter/service/InitPhaseTrigger" -> MixinBooterPatch::initPhaseTrigger;
            case "net/minecraft/launchwrapper/Launch" -> loader == ClassLoader.getSystemClassLoader()
                    ? body("<init>", ForgePatches::applicationClasspath) : null;
            case "net/minecraft/launchwrapper/LaunchClassLoader" ->
                    body("<init>", ForgePatches::delegateBridge);
            case "net/minecraft/block/state/BlockStateContainer$StateImplementation" ->
                    stateTableBuild ? StateTableBuild.PATCH : null;
            case "mezz/jei/plugins/vanilla/anvil/AnvilRecipeMaker" -> JeiAnvil::apply;
            case "net/minecraft/client/renderer/texture/TextureAtlasSprite" -> batchResources ? AtlasBatches.SPRITES : null;
            case "net/minecraftforge/client/model/ModelLoader" -> batchResources ? AtlasBatches.MODELS : null;
            case "net/minecraft/client/renderer/texture/TextureMap", "net/minecraftforge/client/model/ItemLayerModel",
                    "net/minecraft/client/renderer/block/model/ItemModelGenerator" -> batchResources ? AtlasBatches.READERS : null;
            case "net/minecraft/block/state/BlockStateContainer" -> sharedStates ? body("<init>", (c, e) -> {
                if (e instanceof FieldInstruction f && f.opcode() == Opcode.PUTFIELD && f.name().equalsString("field_177625_e")) {
                    c.dup().ldc(ClassDesc.of("net.minecraft.block.state.BlockStateContainer$StateImplementation"))
                            .invokestatic(ClassDesc.of("emberbridge.bridge.StateTables"), "compact",
                                    MethodTypeDesc.ofDescriptor("(Ljava/util/List;Ljava/lang/Class;)V"));
                }
                c.with(e);
            }) : null;
            case "net/minecraftforge/fml/common/launcher/FMLTweaker" ->
                    body("<init>", CodeTransform.ofStateful(SecurityManagerInstall::new));
            case "thedarkcolour/futuremc/world/gen/feature/BeeNestGenerator" -> body("cannotGenerate", (c, e) -> {
                if (e instanceof InvokeInstruction i && i.owner().asInternalName().equals("sun/reflect/Reflection")
                        && i.name().equalsString("getCallerClass")) {
                    c.invokestatic(ClassDesc.of("emberbridge.bridge.CallerClasses"), "getCallerClass", i.typeSymbol());
                } else c.with(e);
            });
            case "net/minecraftforge/fml/common/eventhandler/ASMEventHandler" ->
                    body("createWrapper", CodeTransform.ofStateful(LegacyMods.EventWrapper::new));
            case "net/minecraftforge/fml/common/eventhandler/ListenerList$ListenerListInst" ->
                    listenerCache ? ListenerCache::apply : null;
            case "com/github/alexthe666/iceandfire/entity/EntitySnowVillager" ->
                    ClassTransform.transformingMethodBodies(m -> m.methodName().equalsString("BABY") || m.methodName().equalsString("PROFFESSION"),
                            CodeTransform.ofStateful(MixinBooterPatch.SkipFinalModifierEdit::new));
            case "com/github/alexthe666/iceandfire/event/EventClient" -> body("initializeStoneLayer", modifiersLookup());
            case "com/github/alexthe666/rats/client/ClientProxy" -> body("postInit", modifiersLookup());
            case "net/daveyx0/multimob/client/renderer/MMRenderManager" -> body("init", modifiersLookup());
            case "net/daveyx0/summoner/client/RenderManagerSummon" -> body("addRenderLayers", modifiersLookup());
            case "com/yourmod/aw2fix/client/TestudoModels" -> body("install", modifiersLookup().andThen(LegacyMods::writeAfterModifierEdit));
            case "com/tmtravlr/potioncore/PotionCoreEffects" ->
                    body("replaceVanillaSaturation", modifiersLookup().andThen(LegacyMods::writeAfterModifierEdit));
            case "com/github/alexthe666/iceandfire/event/EventNewMenu" -> body("openMainMenu",
                    CodeTransform.ofStateful(MixinBooterPatch.SkipFinalModifierEdit::new).andThen(LegacyMods::setField));
            case "pl/asie/foamfix/client/deduplicator/Deduplicator" -> body("shouldCheckClass", new CodeTransform() {
                public void atStart(CodeBuilder code) {
                    code.ldc(ClassDesc.of("java.nio.Buffer")).aload(1).invokevirtual(ClassDesc.of("java.lang.Class"),
                            "isAssignableFrom", MethodTypeDesc.ofDescriptor("(Ljava/lang/Class;)Z"));
                    code.ifThen(b -> b.iconst_0().ireturn());
                }
                public void accept(CodeBuilder code, CodeElement e) { code.with(e); }
            });
            case "net/minecraftforge/fml/relauncher/CoreModManager" ->
                    body("handleCascadingTweak", CodeTransform.ofStateful(CascadingTweak::new));
            case "net/minecraftforge/common/util/EnumHelper" -> EnumPatch::apply;
            case "vazkii/quark/base/handler/OverrideRegistryHandler", "codechicken/lib/reflect/ReflectionManager" -> (builder, e) -> {
                if (e instanceof MethodModel m && (m.methodName().equalsString("crackFinalField") || m.methodName().equalsString("removeFinal"))) {
                    LegacyMods.makeWritable(builder, m);
                } else if (e instanceof MethodModel m && (m.methodName().equalsString("register") || m.methodName().equalsString("setField"))) {
                    builder.transformMethod(m, MethodTransform.transformingCode(LegacyMods::setField));
                } else builder.with(e);
            };
            case "vazkii/quark/world/feature/TreeVariants" -> body("preInit", LegacyMods::setField);
            case "com/lycanitesmobs/core/helpers/LMReflectionHelper" -> body("setPrivateFinalValue",
                    CodeTransform.ofStateful(MixinBooterPatch.SkipFinalModifierEdit::new).andThen(LegacyMods::setField));
            case "com/teamwizardry/librarianlib/features/saving/FieldTypeKt" -> body("<clinit>", (code, e) -> {
                if (e instanceof InvokeInstruction call && call.owner().asInternalName().equals("java/lang/Class")
                        && call.name().equalsString("forName")) {
                    code.ldc(ClassDesc.of("com.google.gson.Gson")).invokestatic(ClassDesc.of("emberbridge.bridge.GsonAccess"),
                            "types", MethodTypeDesc.ofDescriptor("(Ljava/lang/String;Ljava/lang/Class;)Ljava/lang/Class;"));
                } else code.with(e);
            });
            case "epicsquid/mysticallib/hax/Hax" -> body("init",
                    CodeTransform.ofStateful(MixinBooterPatch.SkipFinalModifierEdit::new).andThen(LegacyMods::setField));
            case "assets/recipehandler/FurnaceHandler" -> body("installCapture",
                    CodeTransform.ofStateful(MixinBooterPatch.SkipFinalModifierEdit::new).andThen(LegacyMods::setField));
            case "net/minecraftforge/fml/common/registry/ItemStackHolderRef" -> LegacyMods::itemStackHolder;
            case "net/minecraftforge/registries/ObjectHolderRef" ->
                    ClassTransform.transformingMethodBodies(ForgePatches::holderFields);
            case "net/minecraftforge/fml/common/patcher/ClassPatchManager" ->
                    body("setup", ForgePatches::unpack);
            case "net/minecraft/server/MinecraftServer" ->
                    dedicated ? body("run", ForgePatches::recordServerFailure) : null;
            case "net/minecraft/server/dedicated/DedicatedServer" ->
                    dedicated ? body("func_71240_o", ForgePatches::dedicatedExit) : null;
            default -> null;
        };
        boolean checkUuid = LegacyUuidConstants.mightApply(bytes);
        if (patch == null && !checkUuid) return null;
        try {
            ClassFile cf = ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(
                    ClassHierarchyResolver.ofResourceParsing(loader).orElse(ClassHierarchyResolver.ofClassLoading(loader))));
            ClassModel model = cf.parse(bytes);
            if (checkUuid) {
                ClassTransform uuid = LegacyUuidConstants.findPatch(model);
                if (uuid != null) patch = patch == null ? uuid : uuid.andThen(patch);
            }
            if (patch == null) return null;
            byte[] result = cf.transformClass(model, patch);
            System.out.println("[EmberBridge] adapted " + name + " via " + loader);
            return result;
        } catch (RuntimeException problem) {
            problem.printStackTrace(System.err);
            throw problem;
        }
    }

    private static CodeTransform modifiersLookup() {
        return CodeTransform.ofStateful(LegacyMods.SkipModifiersLookup::new);
    }

    private static ClassTransform body(String name, CodeTransform transform) {
        return ClassTransform.transformingMethodBodies(m -> m.methodName().equalsString(name), transform);
    }

    // Forge 2864 first reflects on URLClassLoader to append to the defining loader.
    // Preserve Forge's exception handler and the game loader addURL, tweak queue and order.
    private static final class CascadingTweak implements CodeTransform {
        private boolean parentAppended;

        public void accept(CodeBuilder code, CodeElement element) {
            if (parentAppended || !(element instanceof Instruction)) {
                code.with(element);
            } else if (element instanceof InvokeInstruction call && call.owner().asInternalName().equals("java/lang/reflect/Method")
                    && call.name().equalsString("invoke")) {
                code.aload(3).invokevirtual(ClassDesc.of("java.lang.Object"), "getClass",
                                MethodTypeDesc.ofDescriptor("()Ljava/lang/Class;"))
                        .aload(0).invokestatic(ClassDesc.of("emberbridge.bridge.LauncherClasspath"), "appendJar",
                                MethodTypeDesc.ofDescriptor("(Ljava/lang/Class;Ljava/io/File;)V"))
                        .aconst_null(); // Forge pops the unused Method.invoke result.
                parentAppended = true;
            }
        }
    }

    // MinecraftServer.run calls finalTick on failed initialization and on a crash.
    private static void recordServerFailure(CodeBuilder b, CodeElement e) {
        if (e instanceof InvokeInstruction i && i.name().equalsString("func_71228_a")) {
            b.invokestatic(ClassDesc.of("emberbridge.bridge.ServerExit"), "failed", MethodTypeDesc.ofDescriptor("()V"));
        }
        b.with(e);
    }

    private static void dedicatedExit(CodeBuilder b, CodeElement e) {
        if (e instanceof Instruction i && i.opcode() == Opcode.ICONST_0) {
            b.invokestatic(ClassDesc.of("emberbridge.bridge.ServerExit"), "status", MethodTypeDesc.ofDescriptor("()I"));
        } else {
            b.with(e);
        }
    }

    private static void holderFields(CodeBuilder b, CodeElement e) {
        if (e instanceof InvokeInstruction i && i.owner().asInternalName()
                .equals("net/minecraftforge/registries/ObjectHolderRef$FinalFieldHelper")) {
            b.invokestatic(ClassDesc.of("emberbridge.bridge.HolderFields"), i.name().stringValue(), i.typeSymbol());
        } else {
            b.with(e);
        }
    }

    // When the launcher invokes Launch.main directly, the JDK application loader owns Launch.
    private static void applicationClasspath(CodeBuilder b, CodeElement e) {
        if (e instanceof TypeCheckInstruction check && check.opcode() == Opcode.CHECKCAST
                && check.type().asInternalName().equals("java/net/URLClassLoader")) return;
        if (e instanceof InvokeInstruction i && i.owner().asInternalName().equals("java/net/URLClassLoader")
                && i.name().equalsString("getURLs")) {
            b.pop();
            b.invokestatic(ClassDesc.of("emberbridge.bridge.LauncherClasspath"), "urls",
                    MethodTypeDesc.ofDescriptor("()[Ljava/net/URL;"));
        } else {
            b.with(e);
        }
    }

    private static void delegateBridge(CodeBuilder b, CodeElement e) {
        if (e instanceof ReturnInstruction) {
            b.aload(0).ldc("javax.script.").invokevirtual(
                    ClassDesc.of("net.minecraft.launchwrapper.LaunchClassLoader"), "addClassLoaderExclusion",
                    MethodTypeDesc.ofDescriptor("(Ljava/lang/String;)V"));
            b.aload(0).ldc("javax.activation.UnsupportedDataTypeException").invokevirtual(
                    ClassDesc.of("net.minecraft.launchwrapper.LaunchClassLoader"), "addClassLoaderExclusion",
                    MethodTypeDesc.ofDescriptor("(Ljava/lang/String;)V"));
            b.aload(0).ldc("emberbridge.bridge.").invokevirtual(
                    ClassDesc.of("net.minecraft.launchwrapper.LaunchClassLoader"), "addClassLoaderExclusion",
                    MethodTypeDesc.ofDescriptor("(Ljava/lang/String;)V"));
        }
        b.with(e);
    }

    // The original try block must retain a nonempty instruction range.
    private static final class SecurityManagerInstall implements CodeTransform {
        private boolean constructing;
        public void accept(CodeBuilder b, CodeElement e) {
            if (e instanceof NewObjectInstruction n && n.className().asInternalName()
                    .equals("net/minecraftforge/fml/relauncher/FMLSecurityManager")) {
                constructing = true;
                b.nop();
            } else if (constructing && e instanceof Instruction) {
                if (e instanceof InvokeInstruction i && i.name().equalsString("setSecurityManager")) {
                    constructing = false;
                }
            } else {
                b.with(e);
            }
        }
    }

    private static void unpack(CodeBuilder b, CodeElement e) {
        if (e instanceof InvokeInstruction i) {
            String owner = i.owner().asInternalName();
            if (owner.equals("java/util/jar/Pack200") && i.name().equalsString("newUnpacker")) return;
            if (owner.equals("java/util/jar/Pack200$Unpacker") && i.name().equalsString("unpack")) {
                b.invokestatic(ClassDesc.of("emberbridge.bridge.Pack200Bridge"), "unpack", i.typeSymbol());
                return;
            }
        }
        b.with(e);
    }
}
