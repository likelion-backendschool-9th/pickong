package com.pickong.monitoring.adapter.in.scheduler;

import com.pickong.common.scheduling.JobName;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.scheduling.support.ScheduledMethodRunnable;

final class JobNames {

    private JobNames() {
    }

    /** 예약 메서드가 아니면 null. 스프링이 한 겹 감싼 경우도 풀어 봄 */
    static String of(Runnable task) {
        Runnable current = task;
        for (int i = 0; i < 5 && current != null; i++) {
            if (current instanceof ScheduledMethodRunnable job) {
                return nameOf(job);
            }
            current = delegate(current);
        }
        return null;
    }

    private static String nameOf(ScheduledMethodRunnable job) {
        Method method = job.getMethod();
        JobName label = AnnotationUtils.findAnnotation(method, JobName.class);
        if (label != null && !label.value().isBlank()) {
            return label.value().strip();
        }
        return method.getDeclaringClass().getSimpleName() + "." + method.getName();
    }

    private static Runnable delegate(Runnable task) {
        Class<?> type = task.getClass();
        while (type != null && type != Object.class) {
            for (String fieldName : new String[] {"runnable", "delegate"}) {
                try {
                    Field field = type.getDeclaredField(fieldName);
                    if (!Runnable.class.isAssignableFrom(field.getType())) {
                        continue;
                    }
                    field.setAccessible(true);
                    if (field.get(task) instanceof Runnable next && next != task) {
                        return next;
                    }
                } catch (NoSuchFieldException ignored) {
                    // 이 클래스에는 없는 이름
                } catch (IllegalAccessException ignored) {
                    return null;
                }
            }
            type = type.getSuperclass();
        }
        return null;
    }
}
