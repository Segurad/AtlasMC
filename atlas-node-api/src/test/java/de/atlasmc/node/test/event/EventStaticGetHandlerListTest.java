package de.atlasmc.node.test.event;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import de.atlasmc.event.Event;
import de.atlasmc.test.util.ReflectionUtil;

public class EventStaticGetHandlerListTest {
	
	@Test
	void testBlockEvents() throws Exception {
		testEventPacket("de.atlasmc.node.event.block");
	}
	
	@Test
	void testEntityEvents() throws ClassNotFoundException {
		testEventPacket("de.atlasmc.node.event.entity");
	}
	
	@Test
	void testInventoryEvents() throws ClassNotFoundException {
		testEventPacket("de.atlasmc.node.event.inventory");
	}
	
	@Test
	void testNetworkEvents() throws ClassNotFoundException {
		testEventPacket("de.atlasmc.node.event.network");
	}
	
	@Test
	void testPlayerEvents() throws ClassNotFoundException {
		testEventPacket("de.atlasmc.node.event.player");
	}
	
	@Test
	void testServerEvents() throws ClassNotFoundException {
		testEventPacket("de.atlasmc.node.event.server");
	}
	
	@Test
	void testSocketEvents() throws ClassNotFoundException {
		testEventPacket("de.atlasmc.node.event.socket");
	}

	private void testEventPacket(String string) throws ClassNotFoundException {
		ReflectionUtil.getClassesInPacket(string, (clazz) -> {
			if (!Event.class.isAssignableFrom(clazz))
				return;
			if (Modifier.isAbstract(clazz.getModifiers()))
				return;
			try {
				Method m = clazz.getDeclaredMethod("getHandlerList");
				if (!Modifier.isStatic(m.getModifiers()))
					Assertions.fail("getHandlerList method not static for class: " + clazz.getName());
			} catch (NoSuchMethodException e) {
				Assertions.fail("No static getHandlerList method found in class: " + clazz.getName());
			}
		});
	}

}
