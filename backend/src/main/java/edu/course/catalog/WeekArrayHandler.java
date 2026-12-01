package edu.course.catalog;

import org.apache.ibatis.type.ArrayTypeHandler;
import org.apache.ibatis.type.MappedTypes;
import org.springframework.stereotype.Component;

@Component
@MappedTypes(Integer[].class)
public class WeekArrayHandler extends ArrayTypeHandler {}
