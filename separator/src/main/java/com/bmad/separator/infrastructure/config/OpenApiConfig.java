package com.bmad.separator.infrastructure.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuração OpenAPI/Swagger para documentação de API.
 *
 * Define título, descrição, versão, contato para Swagger UI em /swagger-ui.html.
 */
@Configuration
public class OpenApiConfig {

    /**
     * Bean de configuração OpenAPI.
     *
     * @return OpenAPI com metadados da API
     */
    @Bean
    public OpenAPI separatorOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("XML Fiscal Separator API")
                        .description("API para disparo do processo de separação de XMLs fiscais por prefixo.")
                        .version("1.0.0")
                        .contact(new Contact().name("BMAD Team"))
                        .license(new License().name("Proprietary")));
    }
}

