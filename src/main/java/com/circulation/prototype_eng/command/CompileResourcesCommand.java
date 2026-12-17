package com.circulation.prototype_eng.command;

import com.circulation.prototype_eng.PrototypeEngineering;
import net.minecraft.command.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentTranslation;
import java.nio.file.Files;

public final class CompileResourcesCommand extends CommandBase {
    @Override public String getName() { return "compile"; }
    @Override public String getUsage(ICommandSender sender) { return "/pe resources compile"; }
    @Override public int getRequiredPermissionLevel() { return 2; }
    @Override public boolean checkPermission(MinecraftServer server, ICommandSender sender) {
        return PECommand.canAdminister(sender);
    }

    @Override public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length != 0) throw new WrongUsageException(getUsage(sender));
        try {
            var root = server.getFile("pe-precompiled").toPath();
            Files.createDirectories(root);
            var output = Files.createTempDirectory(root, "export-");
            int count = PrototypeEngineering.proxy.compileResources(output);
            sender.sendMessage(new TextComponentTranslation("commands.prototype_eng.resources.compiled",
                count, output.toAbsolutePath().normalize().toString()));
        } catch (java.io.IOException | RuntimeException failure) {
            PrototypeEngineering.LOGGER.error("Cannot compile PE resource documents", failure);
            throw new CommandException("commands.prototype_eng.resources.compile_failed");
        }
    }
}
