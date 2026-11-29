package com.pickong.place.application.port.out;

import com.pickong.place.domain.model.BusinessHours;
import com.pickong.place.domain.model.HoursException;
import java.util.List;

public interface PlaceHoursPersistencePort {
    void insertBusinessHours(long placeId, List<BusinessHours> hours);

    void insertHoursExceptions(long placeId, List<HoursException> exceptions);

    void replaceBusinessHours(long placeId, List<BusinessHours> hours);

    void replaceHoursExceptions(long placeId, List<HoursException> exceptions);
}
