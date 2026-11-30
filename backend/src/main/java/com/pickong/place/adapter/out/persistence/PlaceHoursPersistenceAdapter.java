package com.pickong.place.adapter.out.persistence;

import com.pickong.place.application.port.out.PlaceHoursPersistencePort;
import com.pickong.place.domain.model.BusinessHours;
import com.pickong.place.domain.model.HoursException;
import java.sql.Types;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class PlaceHoursPersistenceAdapter implements PlaceHoursPersistencePort {

    private final JdbcTemplate jdbc;

    public PlaceHoursPersistenceAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insertBusinessHours(long placeId, List<BusinessHours> hours) {
        jdbc.batchUpdate("""
                INSERT INTO place_business_hours (place_id, day_of_week, open_time, close_time, is_closed)
                VALUES (?, ?, ?, ?, ?)
                """, hours.stream().map(row -> new Object[] {
                    placeId, row.getDayOfWeek(), row.getOpenTime(), row.getCloseTime(), row.isClosed()
                }).toList(), new int[] {Types.BIGINT, Types.INTEGER, Types.INTEGER, Types.INTEGER, Types.BOOLEAN});
    }

    @Override
    public void insertHoursExceptions(long placeId, List<HoursException> exceptions) {
        jdbc.batchUpdate("""
                INSERT INTO place_hours_exceptions (place_id, exception_date, is_closed, open_time, close_time, note)
                VALUES (?, ?, ?, ?, ?, ?)
                """, exceptions.stream().map(row -> new Object[] {
                    placeId, row.getExceptionDate(), row.isClosed(), row.getOpenTime(), row.getCloseTime(), row.getNote()
                }).toList(), new int[] {Types.BIGINT, Types.DATE, Types.BOOLEAN, Types.INTEGER, Types.INTEGER, Types.VARCHAR});
    }

    @Override
    public void replaceBusinessHours(long placeId, List<BusinessHours> hours) {
        jdbc.update("DELETE FROM place_business_hours WHERE place_id = ?", placeId);
        insertBusinessHours(placeId, hours);
    }

    @Override
    public void replaceHoursExceptions(long placeId, List<HoursException> exceptions) {
        jdbc.update("DELETE FROM place_hours_exceptions WHERE place_id = ?", placeId);
        insertHoursExceptions(placeId, exceptions);
    }
}
