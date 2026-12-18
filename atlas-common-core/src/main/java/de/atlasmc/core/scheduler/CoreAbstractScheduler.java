package de.atlasmc.core.scheduler;

import java.lang.Thread.UncaughtExceptionHandler;
import java.util.Arrays;
import java.util.Objects;

import de.atlasmc.log.Log;
import de.atlasmc.plugin.Plugin;
import de.atlasmc.plugin.PluginHandle;
import de.atlasmc.scheduler.AtlasTask;
import de.atlasmc.scheduler.Scheduler;
import de.atlasmc.util.ConcurrentLinkedList;
import de.atlasmc.util.ConcurrentLinkedList.LinkedListIterator;
import de.atlasmc.util.annotation.NotNull;

public abstract class CoreAbstractScheduler implements Scheduler {

	protected final ConcurrentLinkedList<CoreRegisteredTask> asyncTasks;
	protected final ConcurrentLinkedList<CoreRegisteredTask> syncTasks;
	private volatile Scheduler[] children;
	protected final LinkedListIterator<CoreRegisteredTask> asyncIt;
	protected final LinkedListIterator<CoreRegisteredTask> syncIt;
	protected final Object syncInsertLock = new Object();
	protected final Object asyncInsertLock = new Object();

	/**
	 * If this task has been shutdown
	 */
	private volatile boolean dead;
	/**
	 * Tick of sync tasks advanced by {@link #runSyncTasks()}
	 */
	private volatile long syncTick;
	/**
	 * Tick of async tasks advanced by {@link #tickTasks(CoreSchedulerThread)}
	 */
	private volatile long asyncTick;
	protected final Log log;
	private final UncaughtExceptionHandler asyncExceptionHandler;
	
	public CoreAbstractScheduler(Log log) {
		this.log = Objects.requireNonNull(log, "log");
		this.syncTasks = new ConcurrentLinkedList<>();
		this.asyncTasks = new ConcurrentLinkedList<>();
		this.asyncIt = asyncTasks.iterator();
		this.syncIt = syncTasks.iterator();
		this.asyncExceptionHandler = (_, e) -> {
			log.error("Error while executing async task!", e);
		};
	}
	
	@Override
	public AtlasTask runSyncTask(PluginHandle plugin, Runnable task) {
		return runSyncTaskLater(plugin, task, 1);
	}

	@Override
	public AtlasTask runSyncTaskLater(PluginHandle plugin, Runnable task, long delay) {
		AtlasTask atask = asTask(task);
		sync(new CoreDelayedTask(plugin, atask, syncTick, delay));
		return atask;
	}

	@Override
	public AtlasTask runSyncTaskFor(PluginHandle plugin, Runnable task, long delay, long period, long repeats) {
		AtlasTask atask = asTask(task);
		sync(new CoreCountedRepeatingTask(plugin, atask, syncTick, delay, period, repeats));
		return atask;
	}

	@Override
	public AtlasTask runSyncRepeatingTask(PluginHandle plugin, Runnable task, long delay, long period) {
		AtlasTask atask = asTask(task);
		sync(new CoreRepeatingTask(plugin, atask, syncTick, delay, period));
		return atask;
	}

	@Override
	public AtlasTask runAsyncTask(PluginHandle plugin, Runnable task) {
		return runAsyncTaskLater(plugin, task, 1);
	}

	@Override
	public AtlasTask runAsyncTaskLater(PluginHandle plugin, Runnable task, long delay) {
		AtlasTask atask = asTask(task);
		async(new CoreDelayedTask(plugin, atask, asyncTick, delay));
		return atask;
	}

	@Override
	public AtlasTask runAsyncTaskFor(PluginHandle plugin, Runnable task, long delay, long period, long repeats) {
		AtlasTask atask = asTask(task);
		async(new CoreCountedRepeatingTask(plugin, atask, asyncTick, delay, period, repeats));
		return atask;
	}

	@Override
	public AtlasTask runAsyncRepeatingTask(PluginHandle plugin, Runnable task, long delay, long period) {
		AtlasTask atask = asTask(task);
		async(new CoreRepeatingTask(plugin, atask, asyncTick, delay, period));
		return atask;
	}
	
	private void sync(CoreRegisteredTask task) {
		scheduleTask(syncInsertLock, syncTasks, task);
	}
	
	private void async(CoreRegisteredTask task) {
		scheduleTask(asyncInsertLock, asyncTasks, task);
	}
	
	private void scheduleTask(Object lock, ConcurrentLinkedList<CoreRegisteredTask> queue,  CoreRegisteredTask task) {
		if (dead) {
			task.task.notifyShutdown();
			return;
		}
		synchronized (lock) {
			var iter = queue.iterator();
			var taskTick = task.nextTick;
			while (iter.hasNext()) {
				var next = iter.next();
				if (taskTick >= next.nextTick)
					continue;
				iter.addBefore(task);
				return;
			}
			iter.add(task);
		}
	}
	
	@Override
	public synchronized void shutdown() {
		if (dead)
			return;
		dead = true;
		var children = this.children;
		if (children != null) {
			for (Scheduler scd : children) {
				scd.shutdown();
			}
			this.children = null;
		}
		for (CoreRegisteredTask task : asyncTasks) {
			task.task.notifyShutdown();
		}
		asyncTasks.clear();
		for (CoreRegisteredTask task : syncTasks) {
			task.task.notifyShutdown();
		}
		syncTasks.clear();
	}
	
	@Override
	public void runSyncTasks() {
		if (dead)
			return;
		final long tick;
		synchronized (syncInsertLock) {
			tick = ++syncTick;
		}
		if (syncTasks.isEmpty())
			return;
		syncIt.reset();
		while (syncIt.hasNext()) {
			var next = syncIt.next();
			if (next.nextTick > tick)
				break;
			var task = next.task;
			if (task.isCancelled()) {
				syncIt.remove();
				continue;
			}
			try {
				task.run();
			} catch(Throwable e) {
				log.error("Error while executing sync task: " + task.getClass().getName(), e);
				task.cancel();
			}
			syncIt.remove();
			if (!task.isCancelled() && next.nextTick(tick) != -1) // reschedule task if not expired
				sync(next);
		}
	}
	
	@Override
	public final boolean isDead() {
		return dead;
	}
	
	@Override
	public synchronized boolean addChild(Scheduler scheduler) {
		if (dead)
			throw new IllegalStateException("Scheduler is dead!");
		if (scheduler.isDead())
			throw new IllegalArgumentException("Child is dead!");
		var children = this.children;
		if (children == null) {
			this.children = new Scheduler[] { scheduler };
			return true;
		}
		for (var child : children) {
			if (child == scheduler)
				return false;
		}
		children = Arrays.copyOf(children, children.length + 1);
		children[children.length - 1] = scheduler;
		this.children = children;
		return true;
	}
	
	@Override
	public synchronized boolean removeChild(Scheduler scheduler) {
		Objects.requireNonNull(scheduler);
		var children = this.children;
		if (children == null)
			return false;
		final int length = children.length;
		for (int i = 0; i < length; i++) {
			var child = children[i];
			if (child == scheduler) {
				var newLength = length - 1;
				if (newLength == 0) {
					this.children = null;
					return true;
				}
				var newChildren = Arrays.copyOf(children, length - 1);
				if (i < length - 1)
					newChildren[i] = children[length - 1];
				this.children = newChildren;
				return true;
			}
		}
		return false;
	}
	
	/**
	 * Ticks all async tasks and execute them if they are executable
	 * @param master
	 */
	protected void tickTasks(CoreSchedulerThread master) {
		if (dead)
			return;
		final long tick;
		synchronized (asyncInsertLock) {
			tick = ++asyncTick;
		}
		if (!asyncTasks.isEmpty()) {
			asyncIt.reset();
			while (asyncIt.hasNext()) {
				var next = asyncIt.next();
				if (next.nextTick > tick)
					break;
				var task = next.task;
				if (task.isCancelled()) {
					asyncIt.remove();
					continue;
				}
				if (next.running) {
					if (next.skipped++ == 0) // warn on first skip, the total is reported when the task runs again
						log.warn("Skipped execution of async task {} of plugin {} at tick {}, previous execution is still running", task.getClass().getName(), next.plugin.getPlugin().getName(), tick);
				} else {
					if (next.skipped > 0) {
						log.warn("Async task {} of plugin {} skipped {} executions while the previous execution was running", task.getClass().getName(), next.plugin.getPlugin().getName(), next.skipped);
						next.skipped = 0;
					}
					next.running = true;
					if (!master.runAsyncTask(next, asyncExceptionHandler))
						next.running = false;
				}
				asyncIt.remove();
				if (!task.isCancelled() && next.nextTick(tick) != -1) // reschedule task if not expired
					async(next);
			}
		}
		var children = this.children;
		if (children != null) {
			for (Scheduler scheduler : children) {
				if (scheduler instanceof CoreAbstractScheduler child)
					child.tickTasks(master);
			}
		}
	}
	
	@NotNull
	private AtlasTask asTask(Runnable task) {
		Objects.requireNonNull(task, "task");
		if (task instanceof AtlasTask atlasTask) {
			return atlasTask;
		} else {
			return new CoreAtlasTaskWrapper(task);
		}
	}
	
	@Override
	public boolean unregisterPlugin(Plugin plugin) {
		boolean changes = removeTasks(asyncTasks, plugin, true) |
		removeTasks(syncTasks, plugin, true);
		var children = this.children;
		if (children != null) {
			for (Scheduler child : children)
				if (child.unregisterPlugin(plugin))
					changes = true;
		}
		return changes;
	}
	
	@Override
	public boolean unregisterPluginHandle(PluginHandle plugin) {
		boolean changes = removeTasks(asyncTasks, plugin, false) |
		removeTasks(syncTasks, plugin, false);
		var children = this.children;
		if (children != null) {
			for (Scheduler child : children)
				if (child.unregisterPluginHandle(plugin))
					changes = true;
		}
		return changes;
	}
	
	@Override
	public Scheduler createScheduler(Log log) {
		CoreChildScheduler child = new CoreChildScheduler(this, log);
		addChild(child);
		return child;
	}
	
	@Override
	public Log getLogger() {
		return log;
	}
	
	private boolean removeTasks(ConcurrentLinkedList<CoreRegisteredTask> tasks, PluginHandle plugin, boolean byPlugin) {
		if (tasks.isEmpty())
			return false;
		var it = tasks.iterator();
		boolean changes = false;
		while (it.hasNext()) {
			var task = it.next();
			var pl = task.plugin;
			if (pl == plugin || (byPlugin && pl.getPlugin() == plugin)) {
				it.remove();
				task.task.cancel();
				changes = true;
			}
		}
		return changes;
	}
	
}
