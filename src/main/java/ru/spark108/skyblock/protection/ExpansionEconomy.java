package ru.spark108.skyblock.protection;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import org.slf4j.LoggerFactory;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.UUID;

/** Server-thread bridge. Cache the optional API's methods, but recheck the active provider after reloads. */
final class ExpansionEconomy {
    enum Payment { PAID, INSUFFICIENT, FAILED }

    private static boolean reported;
    private final Api api;
    private final String provider;

    private ExpansionEconomy(Api api, String provider) {
        this.api = api;
        this.provider = provider;
    }

    @Nullable
    static ExpansionEconomy current() {
        if (!ModList.get().isLoaded("spark108_economyapi")) return null;
        return Lazy.API == null ? null : Lazy.API.current();
    }

    private static final class Lazy {
        private static final Api API = load();

        @Nullable
        private static Api load() {
            try {
                return new Api(Class.forName("ru.spark108.economyapi.SparkEconomyApi"));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                report(error);
                return null;
            }
        }
    }

    String provider() {
        return provider;
    }

    @Nullable
    String currency(String requested) {
        if (requested == null || requested.isBlank()) return null;
        var name = (String) invoke(api.currency, null, requested);
        return name == null || name.isBlank() ? null : name;
    }

    boolean validAmount(double amount) {
        return Double.isFinite(amount) && amount > 0 && Boolean.TRUE.equals(invoke(api.validAmount, null, amount));
    }

    double balance(ServerPlayer player, String currency) {
        return api.balance(player.server, player.getUUID(), currency);
    }

    Payment withdraw(ServerPlayer player, double amount, String currency) {
        if (!player.server.isSameThread() || !validAmount(amount) || currency(currency) == null
                || !provider.equals(invoke(api.provider, null))) return Payment.FAILED;
        return api.withdraw(player.server, player.getUUID(), amount, currency);
    }

    @Nullable
    private static Object invoke(Method method, @Nullable Object receiver, Object... args) {
        try {
            return method.invoke(receiver, args);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            report(error);
            return null;
        }
    }

    private static void report(Throwable error) {
        if (reported) return;
        reported = true;
        LoggerFactory.getLogger(ExpansionEconomy.class).warn("Island expansion could not use Spark108-EconomyAPI", error);
    }

    /** Resolve both the debit and its result contract before any account can be charged. */
    static final class Api {
        private final Method available, provider, currency, validAmount, balance, withdraw, status, resultBalance;
        private final Object ok, insufficient;

        Api(Class<?> type) throws ReflectiveOperationException {
            available = method(type, "available", boolean.class);
            provider = method(type, "provider", String.class);
            currency = method(type, "currency", String.class, String.class);
            validAmount = method(type, "validAmount", boolean.class, double.class);
            Class<?> result = type.getMethod("balance", MinecraftServer.class, UUID.class, String.class).getReturnType();
            balance = method(type, "balance", result, MinecraftServer.class, UUID.class, String.class);
            withdraw = method(type, "withdraw", result, MinecraftServer.class, UUID.class, double.class, String.class);
            status = result.getMethod("status");
            resultBalance = result.getMethod("balance");
            Class<?> codes = status.getReturnType();
            if (!Modifier.isPublic(result.getModifiers()) || Modifier.isStatic(status.getModifiers())
                    || Modifier.isStatic(resultBalance.getModifiers()) || resultBalance.getReturnType() != double.class
                    || !codes.isEnum()) throw new NoSuchMethodException("Unexpected economy result");
            ok = codes.getField("OK").get(null);
            insufficient = codes.getField("INSUFFICIENT_FUNDS").get(null);
        }

        private static Method method(Class<?> type, String name, Class<?> result, Class<?>... params)
                throws NoSuchMethodException {
            Method method = type.getMethod(name, params);
            if (!Modifier.isStatic(method.getModifiers()) || !method.canAccess(null) || method.getReturnType() != result) {
                throw new NoSuchMethodException(name);
            }
            return method;
        }

        @Nullable
        ExpansionEconomy current() {
            if (!Boolean.TRUE.equals(invoke(available, null))) return null;
            String name = (String) invoke(provider, null);
            return name == null || name.isBlank() ? null : new ExpansionEconomy(this, name);
        }

        double balance(MinecraftServer server, UUID player, String currency) {
            Object result = invoke(balance, null, server, player, currency);
            if (result == null || invoke(status, result) != ok) return Double.NaN;
            Object value = invoke(resultBalance, result);
            return value instanceof Double amount && Double.isFinite(amount) ? amount : Double.NaN;
        }

        Payment withdraw(MinecraftServer server, UUID player, double amount, String currency) {
            Object result = invoke(withdraw, null, server, player, amount, currency);
            Object code = result == null ? null : invoke(status, result);
            return code == ok ? Payment.PAID : code == insufficient ? Payment.INSUFFICIENT : Payment.FAILED;
        }
    }
}
