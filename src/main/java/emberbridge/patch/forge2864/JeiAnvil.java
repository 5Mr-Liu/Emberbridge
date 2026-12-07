package emberbridge.patch.forge2864;

import java.lang.classfile.*;
import java.lang.classfile.attribute.CodeAttribute;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.constant.*;

import static java.lang.constant.ConstantDescs.*;
import static java.lang.constant.DirectMethodHandleDesc.Kind.*;

final class JeiAnvil {
    private static final ClassDesc MAKER = ClassDesc.of("mezz.jei.plugins.vanilla.anvil.AnvilRecipeMaker");
    private static final ClassDesc FACTORY = ClassDesc.of("mezz.jei.api.recipe.IVanillaRecipeFactory");
    private static final ClassDesc WRAPPER = ClassDesc.of("mezz.jei.api.recipe.IRecipeWrapper");
    private static final ClassDesc STACK = ClassDesc.of("net.minecraft.item.ItemStack");
    private static final ClassDesc TAG = ClassDesc.of("net.minecraft.nbt.NBTTagCompound");
    private static final ClassDesc STORAGE = ClassDesc.of("emberbridge.bridge.AnvilRecipes");
    private static final ClassDesc LIST = ClassDesc.of("java.util.List");
    private static final MethodTypeDesc OUTER = MethodTypeDesc.of(CD_void, LIST, FACTORY,
            ClassDesc.of("mezz.jei.api.ingredients.IIngredientRegistry"));
    private static final MethodTypeDesc INNER = MethodTypeDesc.of(CD_void, LIST, FACTORY,
            ClassDesc.of("net.minecraft.enchantment.Enchantment"), STACK);
    private static final MethodTypeDesc SCOPED = INNER.insertParameterTypes(4, STORAGE);
    private static final MethodTypeDesc CREATE = MethodTypeDesc.of(WRAPPER, STACK, LIST, LIST);
    private static final String METHOD = "getBookEnchantmentRecipes";

    static void apply(ClassBuilder builder, ClassElement element) {
        if (element instanceof MethodModel outer && outer.methodName().equalsString(METHOD)
                && outer.methodTypeSymbol().equals(OUTER)) {
            for (MethodModel inner : outer.parent().orElseThrow().methods()) {
                if (!inner.methodName().equalsString(METHOD) || !inner.methodTypeSymbol().equals(INNER)) continue;
                var code = (CodeAttribute) inner.code().orElseThrow();
                builder.transformMethod(outer, MethodTransform.transformingCode(new Generation()));
                builder.withMethod(METHOD, SCOPED, ClassFile.ACC_PRIVATE | ClassFile.ACC_STATIC | ClassFile.ACC_SYNTHETIC,
                        m -> m.transformCode(code, new StoreRecipe(code.maxLocals())));
                return;
            }
        }
        builder.with(element);
    }

    private static final class Generation implements CodeTransform {
        private int storage;

        public void atStart(CodeBuilder b) {
            storage = b.allocateLocal(TypeKind.REFERENCE);
            b.new_(STORAGE).dup()
                    .ldc(MethodHandleDesc.ofMethod(VIRTUAL, STACK, "func_77946_l", MethodTypeDesc.of(STACK)))
                    .ldc(MethodHandleDesc.ofMethod(VIRTUAL, STACK, "func_77978_p", MethodTypeDesc.of(TAG)))
                    .ldc(MethodHandleDesc.ofMethod(VIRTUAL, STACK, "func_77982_d", MethodTypeDesc.of(CD_void, TAG)))
                    .ldc(MethodHandleDesc.ofMethod(VIRTUAL, TAG, "func_74737_b", MethodTypeDesc.of(TAG)))
                    .ldc(MethodHandleDesc.ofMethod(STATIC, STACK, "func_77989_b", MethodTypeDesc.of(CD_boolean, STACK, STACK)))
                    .ldc(MethodHandleDesc.ofMethod(INTERFACE_VIRTUAL, FACTORY, "createAnvilRecipe", CREATE))
                    .invokespecial(STORAGE, "<init>", MethodTypeDesc.of(CD_void, CD_MethodHandle, CD_MethodHandle,
                            CD_MethodHandle, CD_MethodHandle, CD_MethodHandle, CD_MethodHandle))
                    .astore(storage);
        }

        public void accept(CodeBuilder b, CodeElement e) {
            if (e instanceof InvokeInstruction call && call.owner().asSymbol().equals(MAKER)
                    && call.name().equalsString(METHOD) && call.typeSymbol().equals(INNER)) {
                b.aload(storage).invokestatic(MAKER, METHOD, SCOPED);
            } else b.with(e);
        }
    }

    private record StoreRecipe(int storage) implements CodeTransform {
        public void atStart(CodeBuilder b) {
            // The original method reuses slot 4 for its first local.
            b.aload(4).astore(storage);
        }

        public void accept(CodeBuilder b, CodeElement e) {
            if (e instanceof InvokeInstruction call && call.owner().asSymbol().equals(FACTORY)
                    && call.name().equalsString("createAnvilRecipe") && call.typeSymbol().equals(CREATE)) {
                b.aload(storage).invokestatic(STORAGE, "compact",
                        MethodTypeDesc.of(CD_Object, CD_Object, CD_Object, LIST, LIST, STORAGE)).checkcast(WRAPPER);
            } else b.with(e);
        }
    }
}
