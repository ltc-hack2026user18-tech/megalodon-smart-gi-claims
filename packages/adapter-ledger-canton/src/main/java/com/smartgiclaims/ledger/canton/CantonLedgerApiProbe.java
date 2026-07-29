package com.smartgiclaims.ledger.canton;

import com.daml.ledger.api.v2.VersionServiceOuterClass.GetLedgerApiVersionRequest;
import com.daml.ledger.api.v2.VersionServiceOuterClass.GetLedgerApiVersionResponse;
import io.grpc.CallOptions;
import io.grpc.ManagedChannel;
import io.grpc.MethodDescriptor;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import io.grpc.protobuf.ProtoUtils;
import io.grpc.stub.ClientCalls;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

public final class CantonLedgerApiProbe {
  private static final String VERSION_SERVICE = "com.daml.ledger.api.v2.VersionService";

  private CantonLedgerApiProbe() {}

  public static String readVersion(String host, int port, Duration timeout) {
    Objects.requireNonNull(host, "host must not be null");
    Objects.requireNonNull(timeout, "timeout must not be null");
    if (host.isBlank()) {
      throw new IllegalArgumentException("host must not be blank");
    }
    if (port < 1 || port > 65_535) {
      throw new IllegalArgumentException("port must be between 1 and 65535");
    }
    if (timeout.isZero() || timeout.isNegative()) {
      throw new IllegalArgumentException("timeout must be positive");
    }

    ManagedChannel channel = NettyChannelBuilder.forAddress(host, port).usePlaintext().build();
    try {
      GetLedgerApiVersionResponse response =
          ClientCalls.blockingUnaryCall(
              channel,
              versionMethod(),
              CallOptions.DEFAULT.withDeadlineAfter(timeout.toMillis(), TimeUnit.MILLISECONDS),
              GetLedgerApiVersionRequest.getDefaultInstance());
      return response.getVersion();
    } finally {
      shutdown(channel);
    }
  }

  static MethodDescriptor<GetLedgerApiVersionRequest, GetLedgerApiVersionResponse> versionMethod() {
    return MethodDescriptor.<GetLedgerApiVersionRequest, GetLedgerApiVersionResponse>newBuilder()
        .setType(MethodDescriptor.MethodType.UNARY)
        .setFullMethodName(
            MethodDescriptor.generateFullMethodName(VERSION_SERVICE, "GetLedgerApiVersion"))
        .setRequestMarshaller(
            ProtoUtils.marshaller(GetLedgerApiVersionRequest.getDefaultInstance()))
        .setResponseMarshaller(
            ProtoUtils.marshaller(GetLedgerApiVersionResponse.getDefaultInstance()))
        .build();
  }

  private static void shutdown(ManagedChannel channel) {
    channel.shutdownNow();
    try {
      channel.awaitTermination(5, TimeUnit.SECONDS);
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
    }
  }
}
