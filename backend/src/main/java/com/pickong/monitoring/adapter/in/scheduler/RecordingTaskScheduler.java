package com.pickong.monitoring.adapter.in.scheduler;

import com.pickong.monitoring.application.port.in.JobRunUseCase;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.springframework.boot.autoconfigure.task.TaskSchedulingProperties;
import org.springframework.scheduling.Trigger;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.support.SimpleTriggerContext;
import org.springframework.stereotype.Component;

/**
 * 예약 작업의 실행 시각은 스케줄러 시계 그대로 두고, 결과와 다음 시각만 운영 상태에 남김.
 * 앱 Clock 빈은 테스트가 목으로 바꾸면 instant()가 비어 등록 시점에 깨짐.
 * 다음 시각은 한 번 끝난 뒤에만 뒤로 미룸. 예정 시각이 지났는데 안 돌았으면 그 시각이 남음.
 * fixedDelay는 끝난 시각에 지연을 더하고, fixedRate는 끝난 시각이 아니라 이전 예정 시각에 주기를 더함
 */
@Component("taskScheduler")
public class RecordingTaskScheduler extends ThreadPoolTaskScheduler {

    private final JobRunUseCase jobs;

    public RecordingTaskScheduler(JobRunUseCase jobs, TaskSchedulingProperties scheduling) {
        this.jobs = jobs;
        setPoolSize(scheduling.getPool().getSize());
        setThreadNamePrefix(scheduling.getThreadNamePrefix());
        TaskSchedulingProperties.Shutdown shutdown = scheduling.getShutdown();
        setWaitForTasksToCompleteOnShutdown(shutdown.isAwaitTermination());
        if (shutdown.getAwaitTerminationPeriod() != null) {
            setAwaitTerminationMillis(shutdown.getAwaitTerminationPeriod().toMillis());
        }
    }

    @Override
    public ScheduledFuture<?> schedule(Runnable task, Trigger trigger) {
        String name = JobNames.of(task);
        if (name == null) {
            return super.schedule(task, trigger);
        }
        SimpleTriggerContext context = new SimpleTriggerContext(getClock());
        jobs.plan(name, trigger.nextExecution(context));
        return super.schedule(() -> run(name, task, () -> {
            Instant ended = getClock().instant();
            context.update(ended, ended, ended);
            return trigger.nextExecution(context);
        }), trigger);
    }

    @Override
    public ScheduledFuture<?> schedule(Runnable task, Instant startTime) {
        String name = JobNames.of(task);
        if (name == null) {
            return super.schedule(task, startTime);
        }
        jobs.plan(name, startTime);
        return super.schedule(() -> run(name, task, () -> null), startTime);
    }

    @Override
    public ScheduledFuture<?> scheduleWithFixedDelay(Runnable task, Instant startTime, Duration delay) {
        String name = JobNames.of(task);
        if (name == null) {
            return super.scheduleWithFixedDelay(task, startTime, delay);
        }
        jobs.plan(name, startTime);
        return super.scheduleWithFixedDelay(() -> run(name, task, () -> getClock().instant().plus(delay)), startTime, delay);
    }

    @Override
    public ScheduledFuture<?> scheduleWithFixedDelay(Runnable task, Duration delay) {
        String name = JobNames.of(task);
        if (name == null) {
            return super.scheduleWithFixedDelay(task, delay);
        }
        jobs.plan(name, getClock().instant());
        return super.scheduleWithFixedDelay(() -> run(name, task, () -> getClock().instant().plus(delay)), delay);
    }

    @Override
    public ScheduledFuture<?> scheduleAtFixedRate(Runnable task, Instant startTime, Duration period) {
        String name = JobNames.of(task);
        if (name == null) {
            return super.scheduleAtFixedRate(task, startTime, period);
        }
        jobs.plan(name, startTime);
        return super.scheduleAtFixedRate(() -> run(name, task, fixedRateNext(startTime, period)), startTime, period);
    }

    @Override
    public ScheduledFuture<?> scheduleAtFixedRate(Runnable task, Duration period) {
        String name = JobNames.of(task);
        if (name == null) {
            return super.scheduleAtFixedRate(task, period);
        }
        // 시작 시각을 주지 않으면 스프링은 바로 첫 실행을 예약함
        Instant first = getClock().instant();
        jobs.plan(name, first);
        return super.scheduleAtFixedRate(() -> run(name, task, fixedRateNext(first, period)), period);
    }

    /** 실행이 끝날 때마다 이전 예정 시각에 주기를 더한 다음 시각을 돌려줌. 같은 작업은 겹쳐 돌지 않아 순서대로 부름 */
    private Supplier<Instant> fixedRateNext(Instant firstStart, Duration period) {
        AtomicReference<Instant> planned = new AtomicReference<>(firstStart);
        return () -> nextFixedRate(planned.updateAndGet(previous -> previous.plus(period)), getClock().instant());
    }

    /** 다음 예정 시각이 이미 지났으면(작업이 주기보다 오래 걸림) 스프링이 바로 다시 돌리므로 지금으로 봄 */
    static Instant nextFixedRate(Instant planned, Instant now) {
        return planned.isBefore(now) ? now : planned;
    }

    private void run(String name, Runnable task, Supplier<Instant> next) {
        long start = System.nanoTime();
        boolean ok = false;
        try {
            task.run();
            ok = true;
        } finally {
            Instant following = null;
            try {
                following = next.get();
            } catch (RuntimeException ignored) {
                // 다음 시각을 못 구해도 이번 결과는 남김
            }
            jobs.finish(name, getClock().instant(), ok, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start), following);
        }
    }
}
