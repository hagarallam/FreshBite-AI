package com.freshbite.menu;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;

import com.freshbite.config.ProdEnvironmentCheck;

/**
 * Fills an empty menu in the {@code prod} profile with the starting dishes from
 * {@code db/starting-menu.sql} (Lab 6.4). Staff cannot add dishes in v1 (docs/REQUIREMENTS.md F5,
 * "Not included"), so without this a new staging or live database would show an empty menu. It
 * runs only when the menu has no dish at all, so a restart never adds them again or undoes a
 * staff change.
 */
@Component
@Profile(ProdEnvironmentCheck.PROD)
public class StartingMenu implements ApplicationRunner {

    static final String SCRIPT = "db/starting-menu.sql";

    private static final Logger log = LoggerFactory.getLogger(StartingMenu.class);

    private final MenuItemRepository menuItems;
    private final DataSource dataSource;

    public StartingMenu(MenuItemRepository menuItems, DataSource dataSource) {
        this.menuItems = menuItems;
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (menuItems.count() > 0) {
            return;
        }
        new ResourceDatabasePopulator(new ClassPathResource(SCRIPT)).execute(dataSource);
        log.info("Empty menu: added the {} starting dishes", menuItems.count());
    }
}
