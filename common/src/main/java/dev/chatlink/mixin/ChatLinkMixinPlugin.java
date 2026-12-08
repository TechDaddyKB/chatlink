package dev.chatlink.mixin;

import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** Logs each ChatLink mixin as it is applied, so it is easy to confirm they work on every loader. */
public final class ChatLinkMixinPlugin implements IMixinConfigPlugin {
	private static final Logger LOG = LoggerFactory.getLogger("ChatLink");

	@Override
	public void onLoad(String mixinPackage) {
		LOG.info("ChatLink mixin config loaded");
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		return true;
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
		LOG.info("ChatLink mixin applied: {}", mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1));
	}
}
