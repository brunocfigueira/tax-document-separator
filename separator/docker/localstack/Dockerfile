FROM localstack/localstack:3.8

COPY docker/localstack/init-aws.sh /etc/localstack/init/ready.d/init-aws.sh

RUN sed -i 's/\r$//' /etc/localstack/init/ready.d/init-aws.sh \
    && chmod +x /etc/localstack/init/ready.d/init-aws.sh \
    && ls -l /etc/localstack/init/ready.d/init-aws.sh
