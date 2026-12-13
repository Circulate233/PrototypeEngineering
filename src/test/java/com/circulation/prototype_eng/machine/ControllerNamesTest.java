package com.circulation.prototype_eng.machine;

import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.machine.ParallelControllerType;
import com.circulation.prototype_eng.block.BasicMachineControllerBlock;
import com.circulation.prototype_eng.block.ParallelControllerBlock;
import net.minecraft.init.Bootstrap;
import net.minecraft.client.resources.JeiTestLocale;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.translation.LanguageMap;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ControllerNamesTest {
    @Test
    void generatedControllersUseTheDefaultOrOverriddenKeyInTheCurrentLanguage() {
        Bootstrap.register();
        String title = "test.controller_names.machine";
        String controller = "test.controller_names.block";
        var id = new ResourceLocation("controller_names_test", "machine");
        var shape = new ResourceLocation("controller_names_test", "shape");
        var defaultType = MachineType.builder(id, () -> title, shape).build();
        var customType = MachineType.builder(id, () -> title, shape).controllerName(controller).build();
        var defaults = new BasicMachineControllerBlock(defaultType).createItem();
        var customBlock = new BasicMachineControllerBlock(customType);
        var custom = customBlock.createItem();
        var parallelDefault = new ParallelControllerBlock(new ParallelControllerType(id, () -> title, 4, null)).createItem();
        var parallelCustom = new ParallelControllerBlock(new ParallelControllerType(id, () -> title, 4, null, () -> controller)).createItem();
        var translations = LanguageMap.instance.languageList;
        var previous = Map.of(title, translations.getOrDefault(title, ""), controller, translations.getOrDefault(controller, ""));
        try {
            for (var language : Map.of("Machine", "Controller", "机器", "控制器").entrySet()) {
                translations.put(title, language.getKey());
                translations.put(controller, language.getValue());
                assertEquals(language.getKey(), defaults.getItemStackDisplayName(new ItemStack(defaults)));
                assertEquals(language.getValue(), custom.getItemStackDisplayName(new ItemStack(custom)));
                assertEquals(language.getKey(), parallelDefault.getItemStackDisplayName(new ItemStack(parallelDefault)));
                assertEquals(language.getValue(), parallelCustom.getItemStackDisplayName(new ItemStack(parallelCustom)));
                JeiTestLocale.withTranslations(Map.of(controller, language.getValue()), () ->
                    assertEquals(language.getValue(), customBlock.getLocalizedName()));
                assertEquals(customBlock.getTranslationKey(), custom.getTranslationKey());
                assertEquals(customBlock.getTranslationKey(), custom.getTranslationKey(new ItemStack(custom)));
                assertEquals(language.getKey(), new net.minecraft.util.text.TextComponentTranslation(customType.displayName().getTranslationKey()).getUnformattedText());
            }
            translations.remove(controller);
            assertEquals(controller, custom.getItemStackDisplayName(new ItemStack(custom)));
        } finally {
            previous.forEach((key, value) -> {
                if (value.isEmpty()) translations.remove(key);
                else translations.put(key, value);
            });
        }
    }
}
