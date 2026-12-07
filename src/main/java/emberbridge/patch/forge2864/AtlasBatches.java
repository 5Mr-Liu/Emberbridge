package emberbridge.patch.forge2864;

import java.lang.classfile.*;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.classfile.instruction.ReturnInstruction;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import static java.lang.constant.ConstantDescs.*;

final class AtlasBatches {
    private static final ClassDesc SPRITE = ClassDesc.of("net.minecraft.client.renderer.texture.TextureAtlasSprite");
    private static final ClassDesc PACKED = ClassDesc.of("emberbridge.bridge.PackedFrames");
    private static final ClassDesc LIST = ClassDesc.of("java.util.List");
    private static final String FRAME = "func_147965_a";
    private static final String READ_ONLY = "emberbridge$readFrame";
    private static final MethodTypeDesc FRAME_TYPE = MethodTypeDesc.ofDescriptor("(I)[[I");

    static final ClassTransform SPRITES = ClassTransform.transformingMethodBodies(
            m -> m.methodName().equalsString("func_147963_d"), (c, e) -> {
                if (e instanceof InvokeInstruction call && call.name().equalsString("func_110968_a")) {
                    Label keep = c.newLabel();
                    c.aload(0).invokevirtual(CD_Object, "getClass", MethodTypeDesc.of(CD_Class)).ldc(SPRITE).if_acmpne(keep);
                    c.aload(0).invokevirtual(SPRITE, "func_130098_m", MethodTypeDesc.of(CD_boolean)).ifne(keep);
                    c.invokestatic(PACKED, "stage", MethodTypeDesc.of(LIST, LIST)).labelBinding(keep);
                }
                c.with(e);
            }).andThen(ClassTransform.endHandler(b -> b.withMethodBody(READ_ONLY, FRAME_TYPE,
                    ClassFile.ACC_PUBLIC | ClassFile.ACC_SYNTHETIC, c -> {
                        Label original = c.newLabel();
                        c.aload(0).getfield(SPRITE, "field_110976_a", LIST).instanceOf(PACKED).ifeq(original);
                        c.aload(0).getfield(SPRITE, "field_110976_a", LIST).checkcast(PACKED).iload(1)
                                .invokevirtual(PACKED, "readOnly", FRAME_TYPE).areturn();
                        c.labelBinding(original).aload(0).iload(1).invokevirtual(SPRITE, FRAME, FRAME_TYPE).areturn();
                    })));

    static final ClassTransform READERS = ClassTransform.transformingMethodBodies(m -> switch (m.methodName().stringValue()) {
        case "finishLoading", "getQuadsForSprite", "func_178393_a" -> true;
        default -> false;
    }, (c, e) -> {
        if (e instanceof InvokeInstruction call && call.owner().asSymbol().equals(SPRITE) && call.name().equalsString(FRAME)) {
            c.invokevirtual(SPRITE, READ_ONLY, FRAME_TYPE);
        } else c.with(e);
    });

    static final ClassTransform MODELS = ClassTransform.transformingMethodBodies(
            m -> m.methodName().equalsString("func_177570_a"), CodeTransform.ofStateful(Groups::new));

    private static final class Groups implements CodeTransform {
        private boolean modelKeys;
        public void accept(CodeBuilder c, CodeElement e) {
            if (e instanceof ReturnInstruction) c.invokestatic(PACKED, "endBatch", MethodTypeDesc.of(CD_void));
            c.with(e);
            if (e instanceof InvokeInstruction call) {
                if (modelKeys && call.owner().asInternalName().equals("java/util/Set") && call.name().equalsString("iterator")) {
                    c.invokestatic(PACKED, "bakeGroups", MethodTypeDesc.ofDescriptor("(Ljava/util/Iterator;)Ljava/util/Iterator;"));
                }
                modelKeys = call.owner().asInternalName().equals("com/google/common/collect/HashMultimap") && call.name().equalsString("keySet");
            }
        }
    }
}
