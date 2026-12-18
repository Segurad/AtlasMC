package de.atlasmc.event;

import java.io.IOException;
import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

import de.atlasmc.Atlas;
import de.atlasmc.plugin.Plugin;
import de.atlasmc.plugin.PluginDataHolder;
import de.atlasmc.plugin.PluginHandle;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.Nullable;
import de.atlasmc.util.annotation.ThreadSafe;
import de.atlasmc.util.configuration.ConfigurationSection;
import de.atlasmc.util.configuration.file.YamlConfiguration;
import de.atlasmc.util.configuration.file.YamlConfigurationFactory;
import de.atlasmc.util.iterator.ArrayIterator;

/**
 * This class holds all {@link EventExecutor} for the Event it is used
 */
@ThreadSafe
public class HandlerList implements PluginDataHolder {
	
	protected static final EventExecutor[] EMPTY = {};
	protected static final List<WeakReference<HandlerList>> HANDLERS = new CopyOnWriteArrayList<>();
	private static final ReferenceQueue<HandlerList> REF_QUEUE = new ReferenceQueue<>();
	
	protected final Lock modLock = new ReentrantLock();
	protected volatile EventExecutor[] globalExecutors = EMPTY;
	protected volatile EventExecutor defaultExecutor;
	
	public HandlerList() {
		registerHandlerList();
	}
	
	/**
	 * Sets the DefaultEventExecutor<br>
	 * <br>
	 * The DefaultEventExecutor is always the last EventExecutor called, ignoring the flags ({@link EventPriority} and ignoreCancelled)
	 * @param defaultExecutor
	 */
	public void setDefaultExecutor(EventExecutor defaultExecutor) {
		this.defaultExecutor = defaultExecutor;
	}
	
	/**
	 * Returns the DefaultEventExecutor of this HandlerList by Default it is the {@link EventExecutor#VOID_EXECUTOR}
	 * @return a EventExecutor
	 */
	public EventExecutor getDefaultExecutor() {
		return defaultExecutor;
	}
	
	/**
	 * Fires the Event for the Default event executor
	 * @param event
	 * @param log the logger error should be send to
	 */
	protected void fireDefaultExecutor(EventExecutor executor, Event event) {
		if (executor == null || event.isHandled && !executor.ignoreHandled)
			return;
		try {
			executor.fireEvent(event);
		} catch (InvocationTargetException ex) {
			executor.plugin.getLogger().error("Error while event handling with default handler for: " + event.getName(), ex.getCause());
		} catch (Exception ex) {
			executor.plugin.getLogger().error("Error while event handling with default handler for: " + event.getName(), ex);
		}
	}
	
	/**
	 * Registers this HandlerList
	 */
	private final void registerHandlerList() {
		removeStaleEntries();
		HANDLERS.add(new WeakReference<>(this, REF_QUEUE));
	}
	
	protected static final void removeStaleEntries() {
		Reference<?> ref = null;
		while ((ref = REF_QUEUE.poll()) != null) {
			HANDLERS.remove(ref);
		}
	}
	
	public void registerExecutor(@NotNull EventExecutor executor) {
		Objects.requireNonNull(executor, "executor");
		modLock.lock();
		try {
			this.globalExecutors = register(globalExecutors, executor);
		} finally {
			modLock.unlock();
		}
	}
	
	public void registerExecutor(@NotNull EventExecutor executor, Object... context) {
		registerExecutor(executor);
	}
	
	/**
	 * Creates a ordered copy of the given array with the executor inserted
	 * @param exes
	 * @param executor
	 */
	protected EventExecutor[] register(final EventExecutor[] exes, final EventExecutor executor) {
		if (exes.length == 0) {
			return new EventExecutor[]{ executor };
		}
		final int priority = executor.priority.ordinal();
		int insertIndex = -1;
		for (int i = 0; i < exes.length; i++) {
			EventExecutor exe = exes[i];
			if (exe == executor)
				return exes; // no need for modification already present
			if (exes[i].priority.ordinal() > priority) {
				insertIndex = i;
				break;
			}
		}
		// check if append
		if (insertIndex == -1) { 
			var newExes = Arrays.copyOf(exes, exes.length + 1);
			newExes[exes.length] = executor;
			return newExes;
		}
		// insert
		EventExecutor[] newExes = new EventExecutor[exes.length + 1];
		System.arraycopy(exes, 0, newExes, 0, insertIndex);
		newExes[insertIndex] = executor;
		System.arraycopy(exes, insertIndex, newExes, insertIndex + 1, exes.length - insertIndex);
		return newExes;
	}
	
	protected <T> void register(final T context, final Map<T, EventExecutor[]> contextExecutors, final EventExecutor executor) {
		Objects.requireNonNull(context, "context");
		Objects.requireNonNull(executor, "executor");
		try {
			modLock.lock();
			final EventExecutor[] executors = contextExecutors.get(context);
			if (executors == null || executors.length == 0) {
				contextExecutors.put(context, new EventExecutor[] { executor });
				return;
			}
			final EventExecutor[] newExecutors = register(executors, executor);
			if (executors != newExecutors)
				contextExecutors.put(context, newExecutors);
		} finally {
			modLock.unlock();
		}
	}
	
	protected static <T> Iterator<EventExecutor> getContextIterator(T context, Map<T, EventExecutor[]> contextExecutors) {
		if (context == null)
			throw new IllegalArgumentException("Context can not be null!");
		final EventExecutor[] list = contextExecutors.get(context);
		return list == null || list.length == 0 ? null : new ArrayIterator<>(list, false);
	}
	
	/**
	 * Returns a iterator for the global executors or null if no executors present
	 * @return iterator or null
	 */
	@Nullable
	public Iterator<EventExecutor> getExecutors() {
		return new ArrayIterator<>(globalExecutors, false);
	}
	
	/**
	 * Calls a event for all registered {@link EventExecutor}s of the given event
	 * If a event is marked as sync in needs to be called in a sync way.
	 * If the event is a instance of {@link GenericEvent}, {@link SyncThreadHolder#isSync()} will be used to check the sync state.
	 * Otherwise the sync state will be check by {@link LocalAtlasNode#isSync()}
	 * @param event the event to call
	 */
	public static void callEvent(@NotNull final Event event) {
		if (!event.isAsync) {
			if (event instanceof GenericEvent<?, ?> gEvent) {
				if (!gEvent.getSyncThreadHolder().isSync())
					throw new EventException("Tried to call sync event asynchronous!");
			} else if (!Atlas.isMainThread()) {
				throw new EventException("Tried to call sync event asynchronous!");
			}
		}
		final HandlerList handlers = event.getHandlers();
		handlers.callEvent(event, event instanceof Cancellable);
	}
	
	/**
	 * Calls all EventExecutors of this HandlerList.
	 * This Method will be called by the static Method {@link #callEvent(Event)} and should be used for children to fire Events
	 * @param event
	 * @param cancellable
	 */
	protected void callEvent(final Event event, boolean cancellable) {
		final EventExecutor[] handlers = globalExecutors;
		final EventExecutor defaultHandler = defaultExecutor;
		if (handlers.length == 0) {
			fireDefaultExecutor(defaultHandler, event);
			return;
		}
		fireExecutors(event, handlers, defaultHandler);
	}
	
	protected void fireExecutors(final Event event, final EventExecutor[] executors, final EventExecutor defaultHandler) {
		boolean defaultHandlerFired = false;
		final boolean cancellable = event instanceof Cancellable;
		for (EventExecutor exe : executors){
			if (exe.priority == EventPriority.MONITOR && !defaultHandlerFired) {
				defaultHandlerFired = true;
				fireDefaultExecutor(defaultHandler, event);
			}
			if ((event.isHandled && !exe.ignoreHandled) || 
					(!exe.ignoreCancelled && (cancellable && ((Cancellable) event).isCancelled())))
				continue;
			try {
				exe.fireEvent(event);
			} catch (Exception ex) {
				exe.plugin.getLogger().error("Error while event handling for: " + event.getName(), ex);
			}
		}
		if (!defaultHandlerFired) // no monitor executors present
			fireDefaultExecutor(defaultHandler, event);
	}
	
	/**
	 * Fires the Event for all Executors with a lower or equal priority.
	 * Does not fire the default executor!
	 * @param executors
	 * @param priority
	 * @param event event
	 * @param log the logger all error should be send to
	 * @param cancellable whether or not the event extends {@link Cancellable}
	 * @return next index
	 */
	protected static int fireEvents(final EventExecutor[] executors, final int start, final int priority, final Event event, final boolean cancellable) {
		if (start >= executors.length) 
			return start;
		final int length = executors.length;
		for (int i = start; i < length; i++) {
			EventExecutor exe = executors[i];
			if (exe.priority.ordinal() > priority) 
				return i;
			if ((event.isHandled && !exe.ignoreHandled) || 
					(!exe.ignoreCancelled && (cancellable && ((Cancellable) event).isCancelled())))
				continue;
			try {
				exe.fireEvent(event);
			} catch (Exception ex) {
				exe.plugin.getLogger().error("Error while event handling for: " + event.getName(), ex);
			}
		}
		return length; // list fully iterated no executors left
	}
	
	/**
	 * Unregisters the Listener from all HandlerLists
	 * @param listener
	 */
	public static void unregisterListenerGlobal(@NotNull Listener listener) {
		synchronized (HANDLERS) {
			removeStaleEntries();
			for (WeakReference<HandlerList> ref : HANDLERS) {
				if (ref.refersTo(null))
					continue;
				HandlerList list = ref.get();
				if (list == null)
					continue;
				list.unregisterListener(listener);
			}
		}
	}
	
	/**
	 * Unregisters the Listener of a Plugin from all HandlerLists
	 * @param plugin
	 */
	public static void unregisterPluginListenerGlobal(@NotNull Plugin plugin) {
		Objects.requireNonNull(plugin, "plugin");
		synchronized (HANDLERS) {
			removeStaleEntries();
			for (WeakReference<HandlerList> ref : HANDLERS) {
				if (ref.refersTo(null))
					continue;
				HandlerList list = ref.get();
				if (list == null)
					continue;
				list.unregisterPlugin(plugin);
			}
		}
	}

	
	/**
	 * Unregisters the Listener of a Plugin from all HandlerLists
	 * @param plugin
	 */
	public static void unregisterPluginHandleListenerGlobal(@NotNull PluginHandle plugin) {
		Objects.requireNonNull(plugin, "plugin");
		synchronized (HANDLERS) {
			removeStaleEntries();
			for (WeakReference<HandlerList> ref : HANDLERS) {
				if (ref.refersTo(null))
					continue;
				HandlerList list = ref.get();
				if (list == null)
					continue;
				list.unregisterPluginHandle(plugin);
			}
		}
	}

	/**
	 * Unregisters the Listener from this HandlerList
	 * @param listener
	 */
	public void unregisterListener(Listener listener) {
		Objects.requireNonNull(listener, "listener");
		try {
			modLock.lock();
			globalExecutors = internalUnregister(listener, globalExecutors);
		} finally {
			modLock.unlock();
		}
	}
	
	@Override
	public boolean unregisterPlugin(Plugin plugin) {
		Objects.requireNonNull(plugin, "plugin");
		try {
			modLock.lock();
			return internalUnregister(plugin, true);
		} finally {
			modLock.unlock();
		}
	}
	
	@Override
	public boolean unregisterPluginHandle(PluginHandle plugin) {
		Objects.requireNonNull("plugin");
		try {
			modLock.lock();
			return internalUnregister(plugin, false);
		} finally {
			modLock.unlock();
		}
	}
	
	/**
	 * Called to unregister executors for the given {@link PluginHandle}.
	 * If byPlugin is true all executors associated with the {@link Plugin} should be unregistered.
	 * Should only be called while {@link #modLock} is acquired!
	 * @param plugin
	 * @param byPlugin
	 * @return true if changes were made
	 */
	protected boolean internalUnregister(PluginHandle plugin, boolean byPlugin) {
		if (defaultExecutor != null && defaultExecutor.plugin == plugin)
			defaultExecutor = null;
		var oldExecutors = globalExecutors;
		var newExecutors = internalUnregister(plugin, oldExecutors, byPlugin); 
		globalExecutors = newExecutors;
		return oldExecutors != newExecutors;
	}
	
	/**
	 * 
	 * @param listener
	 * @param executors
	 * @return
	 */
	protected static EventExecutor[] internalUnregister(final Listener listener, final EventExecutor[] executors) {
		assert listener != null;
		final int length = executors.length;
		if (length == 0)
			return executors;
		int newLength = length;
		for (EventExecutor exe : executors) {
			if (exe.listener == listener)
				newLength--;
		}
		if (newLength == length)
			return executors; // no modification required
		if (newLength == 0)
			return EMPTY;
		final EventExecutor[] newExes = new EventExecutor[newLength];
		for (int i = 0, j = 0; i < length; i++) {
			EventExecutor exe = executors[i];
			if (exe.listener == listener)
				continue;
			newExes[j++] = exe;
		}
		return newExes;
	}
	
	protected static void internalUnregister(final Listener listener, final Map<?, EventExecutor[]> contextExecutors) {
		for (Entry<?, EventExecutor[]> entry : contextExecutors.entrySet()) {
			final Object key = entry.getKey();
			final EventExecutor[] executors = entry.getValue();
			final EventExecutor[] newExecutors = internalUnregister(listener, executors);
			if (executors == newExecutors)
				continue;
			if (newExecutors.length == 0) {
				contextExecutors.remove(key, entry.getValue());
			} else {
				entry.setValue(newExecutors);
			}
		}
	}
	
	/**
	 * Removes all {@link EventException} form the given array that belong to the given {@link PluginHandle}.
	 * Changes should only be made while {@link #modLock} is acquired!
	 * When changes are made a new array is returned.
	 * @param plugin
	 * @param executors
	 * @param byPlugin if true executors are unregistered by the plugin not the handle
	 * @return executors
	 */
	@NotNull
	protected static EventExecutor[] internalUnregister(PluginHandle plugin, EventExecutor[] executors, boolean byPlugin) {
		assert plugin != null;
		final int length = executors.length;
		if (length == 0)
			return executors;
		
		if (byPlugin && plugin.getPlugin() != plugin)
			throw new IllegalArgumentException("Given handle is not a plugin!");
		
		int newLength = length;
		// counting elements to remove
		for (EventExecutor exe : executors) {
			if (exe.plugin == plugin || (byPlugin && exe.plugin.getPlugin() == plugin))
				newLength--;
		}
		if (newLength == length)
			return executors; // no modification required
		if (newLength == 0)
			return EMPTY;
		// build new array containing only elements not removed
		final EventExecutor[] newExes = new EventExecutor[newLength];
		for (int i = 0, j = 0; i < length; i++) {
			EventExecutor exe = executors[i];
			if (exe.plugin == plugin || (byPlugin && exe.plugin.getPlugin() == plugin))
				continue;
			newExes[j++] = exe;
		}
		return newExes;
	}
	
	/**
	 * Removes all executors form the context map using the given handle.
	 * Changes should only be made while {@link #modLock} is acquired!
	 * @param plugin
	 * @param contextExecutors
	 * @param byPlugin if true executors are unregistered by the plugin not the handle
	 * @return true if changed
	 */
	protected static boolean internalUnregister(final PluginHandle plugin, final Map<?, EventExecutor[]> contextExecutors, boolean byPlugin) {
		if (byPlugin && plugin.getPlugin() != plugin)
			throw new IllegalArgumentException("Given handle is not a plugin!");
		boolean changes = false;
		for (Entry<?, EventExecutor[]> entry : contextExecutors.entrySet()) {
			final Object key = entry.getKey();
			final EventExecutor[] executors = entry.getValue();
			final EventExecutor[] newExecutors = internalUnregister(plugin, executors, byPlugin);
			if (executors == newExecutors)
				continue;
			changes = true;
			if (newExecutors.length == 0) {
				contextExecutors.remove(key, entry.getValue());
			} else {
				entry.setValue(newExecutors);
			}
		}
		return changes;
	}
	
	/**
	 * If the Listener contains a e.g. a {@link AbstractServerEvent}, you may add a {@link LocalServer} or {@link ServerGroup} for registration.
	 * If there are multiple LocalServers or/and ServerGroups it will registered for all.
	 * If not present or does not contain a specific Object the EventHandler will be registered as Global.
	 * @param plugin the plugin this listener belongs to
	 * @param listener
	 * @param context the context in which this listener should be registered
	 */
	public static void registerListener(PluginHandle plugin, Listener listener, Object... context) {
		List<EventExecutor> exes = MethodEventExecutor.getExecutors(plugin, listener);
		for (EventExecutor exe : exes) {
			HandlerList handlers = getHandlerListOf(exe.eventClass);
			handlers.registerExecutor(exe, context);
		}
	}
	
	/**
	 * Registers a functional listener for a given event
	 * @param <E> type of event
	 * @param plugin the plugin this listener belongs to
	 * @param eventClass the event type the listener handles
	 * @param listener the listener function
	 * @param context optional context for registration
	 */
	public static <E extends Event> void registerFunctionalListener(PluginHandle plugin, Class<E> eventClass, FunctionalListener<E> listener, Object... context) {
		HandlerList handlers = getHandlerListOf(eventClass);
		FunctionalListenerExecutor exe = new FunctionalListenerExecutor(plugin, eventClass, listener);
		handlers.registerExecutor(exe, context);
	}
	
	public static boolean loadAutoregisterListeners(Plugin plugin) {
		var in = plugin.getResourceAsStream(ListenerAutoregisterProcessor.RESOURCE_LOCATION);
		if (in == null)
			return false;
		var log = plugin.getLogger();
		YamlConfiguration config;
		try {
			config = YamlConfigurationFactory.INSTANCE.load(in);
		} catch (IOException e) {
			log.error("Failed to load auto listener configuration!", e);
			return false;
		}
		return loadAutoregisterListeners(plugin, config);
	}
	
	public static boolean loadAutoregisterListeners(Plugin plugin, ConfigurationSection config) {
		var classes = config.getStringList("listeners", List.of());
		if (classes.isEmpty())
			return false;
		var loader = plugin.getClass().getClassLoader();
		var log = plugin.getLogger();
		boolean added = false;
		for (var rawClazz : classes) {
			Class<?> clazz;
			try {
				clazz = loader.loadClass(rawClazz);
			} catch (ClassNotFoundException e) {
				log.error("Failed to load class for auto listener: {}", rawClazz);
				continue;
			}
			if (!Listener.class.isAssignableFrom(clazz)) {
				log.error("Auto listener class is not assignable from listener class: {}", rawClazz);
				continue;
			}
			Listener listener;
			try {
				listener = (Listener) clazz.getConstructor().newInstance();
			} catch (InstantiationException | IllegalAccessException | IllegalArgumentException
					| InvocationTargetException | NoSuchMethodException e) {
				log.error("Failed to create new auto listener instance: " + rawClazz, e);
				continue;
			}
			var executors = MethodEventExecutor.getExecutors(plugin, listener);
			var annotation = clazz.getDeclaredAnnotation(ListenerAutoregister.class);
			if (annotation == null) {
				log.error("Class is not marked with ListenerAutoregister annotation: " + clazz);
				continue;
			}
			final var isDefault = annotation.isDefault();
			for (var exe : executors) {
				Class<? extends Event> eventClazz = exe.eventClass;
				HandlerList handlers = HandlerList.getHandlerListOf(eventClazz);
				if (isDefault) {
					log.debug("Set default executor for event: {}", eventClazz.getSimpleName());
					handlers.setDefaultExecutor(exe);
				} else {
					log.debug("Registered executor for event: {}", eventClazz.getSimpleName());
					handlers.registerExecutor(exe);
				}
				added = true;
			}
			log.debug("Registered auto listener: {}", rawClazz);
		}
		return added;
	}
	
	/**
	 * Returns the HandlerList of a event class
	 * @param eventClass
	 * @return handler list
	 */
	public static HandlerList getHandlerListOf(Class<? extends Event> eventClass) {
		Method m;
		try {
			m = eventClass.getMethod("getHandlerList");
		} catch (NoSuchMethodException e) {
			throw new EventException("Unable to find static getHandlerList method in: " + eventClass.getName());
		} catch (SecurityException e) {
			throw new EventException("Unable to access static getHandlerList method in: " + eventClass.getName());
		}
		HandlerList h;
		try {
			h = (HandlerList) m.invoke(null);
		} catch (IllegalAccessException | InvocationTargetException e) {
			throw new EventException("Unable to call static getHandlerList method!", e);
		}
		if (h == null)
			throw new EventException("Event class does not return a HandlerList: " + eventClass.getName());
		return h;
	}

}
