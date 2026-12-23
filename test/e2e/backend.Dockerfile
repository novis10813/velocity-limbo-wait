FROM busybox:musl AS busybox
FROM ghcr.io/quozul/picolimbo:v1.16.1-mc26.4.1
COPY --from=busybox /bin/busybox /busybox
ENTRYPOINT ["/busybox", "sh", "-c", "/busybox sleep 75; exec pico_limbo -c /data/server.toml --skip-banner"]
CMD []
