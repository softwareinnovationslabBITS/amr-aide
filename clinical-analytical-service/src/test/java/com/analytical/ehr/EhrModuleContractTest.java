package com.analytical.ehr;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.type.filter.RegexPatternTypeFilter;
import org.springframework.data.repository.Repository;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;

import java.beans.BeanInfo;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EhrModuleContractTest {

    private static final String BASE_PACKAGE = "com.analytical.ehr";

    @Test
    void everyMainClassHasAReasonableContract() throws Exception {
        List<Class<?>> classes = scanMainClasses();
        assertFalse(classes.isEmpty(), "No EHR classes discovered");

        for (Class<?> clazz : classes) {
            assertClassContract(clazz);
        }
    }

    private static List<Class<?>> scanMainClasses() throws Exception {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new RegexPatternTypeFilter(Pattern.compile(".*")));
        List<Class<?>> classes = new ArrayList<>();
        for (var beanDefinition : scanner.findCandidateComponents(BASE_PACKAGE)) {
            String className = beanDefinition.getBeanClassName();
            if (className == null || className.endsWith("Test") || className.contains("$")) {
                continue;
            }
            classes.add(Class.forName(className));
        }
        classes.sort(Comparator.comparing(Class::getName));
        return classes;
    }

    private static void assertClassContract(Class<?> clazz) throws Exception {
        assertTrue(clazz.getPackageName().startsWith(BASE_PACKAGE), "Wrong package: " + clazz.getName());

        if (clazz.isAnnotation() || clazz.isSynthetic()) {
            return;
        }
        if (clazz.isEnum()) {
            assertTrue(clazz.getEnumConstants().length > 0, "Enum has no values: " + clazz.getName());
            return;
        }
        if (clazz.isInterface()) {
            if (clazz.getSimpleName().endsWith("Repository")) {
                assertTrue(Repository.class.isAssignableFrom(clazz), "Repository contract missing: " + clazz.getName());
            }
            return;
        }
        if (clazz.getSimpleName().endsWith("Application")) {
            assertTrue(clazz.isAnnotationPresent(org.springframework.boot.autoconfigure.SpringBootApplication.class));
        }
        if (clazz.getSimpleName().endsWith("Config")) {
            assertTrue(clazz.isAnnotationPresent(Configuration.class));
        }
        if (clazz.getSimpleName().endsWith("Controller")) {
            assertTrue(clazz.isAnnotationPresent(RestController.class) || clazz.isAnnotationPresent(Controller.class));
        }
        if (clazz.getSimpleName().endsWith("Service")) {
            assertTrue(clazz.isAnnotationPresent(Service.class));
        }
        if (clazz.getSimpleName().endsWith("Filter") || clazz.getSimpleName().endsWith("Provider")) {
            assertTrue(clazz.isAnnotationPresent(Component.class) || clazz.getSimpleName().endsWith("Provider"));
        }
        if (clazz.getSimpleName().endsWith("Exception")) {
            assertTrue(Throwable.class.isAssignableFrom(clazz));
        }
        if (isBeanLike(clazz) && Modifier.isPublic(clazz.getModifiers())) {
            assertBeanContract(clazz);
        }
    }

    private static boolean isBeanLike(Class<?> clazz) {
        String packageName = clazz.getPackageName();
        String simpleName = clazz.getSimpleName();
        return packageName.contains(".dto.")
                || packageName.contains(".entity.")
                || packageName.contains(".messaging.")
                || simpleName.endsWith("DTO")
                || simpleName.endsWith("Data")
                || simpleName.endsWith("Message")
                || simpleName.endsWith("Response")
                || simpleName.endsWith("Request")
                || simpleName.endsWith("Result")
                || simpleName.endsWith("Key")
                || simpleName.endsWith("Outcome");
    }

    private static void assertBeanContract(Class<?> clazz) throws Exception {
        if (clazz.isRecord()) {
            assertTrue(clazz.getRecordComponents().length > 0, "Record has no components: " + clazz.getName());
            return;
        }

        BeanInfo beanInfo = Introspector.getBeanInfo(clazz, Object.class);
        for (Field field : clazz.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            PropertyDescriptor descriptor = findPropertyDescriptor(beanInfo.getPropertyDescriptors(), field.getName());
            assertNotNull(descriptor, "Missing bean property for field '" + field.getName() + "' in " + clazz.getName());
            assertTrue(descriptor.getReadMethod() != null || descriptor.getWriteMethod() != null,
                    "Missing accessor for field '" + field.getName() + "' in " + clazz.getName());
        }
    }

    private static PropertyDescriptor findPropertyDescriptor(PropertyDescriptor[] descriptors, String name) {
        for (PropertyDescriptor descriptor : descriptors) {
            if (descriptor.getName().equals(name)) {
                return descriptor;
            }
        }
        return null;
    }
}