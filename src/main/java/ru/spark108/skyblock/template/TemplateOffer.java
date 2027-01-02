package ru.spark108.skyblock.template;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.math.BigDecimal;

/** The exact price and resolved account that a player confirms. Never use a client quote to charge. */
public record TemplateOffer(double price, String currency, String provider) {
    public static final TemplateOffer FREE = new TemplateOffer(0, "", "");
    public static final StreamCodec<FriendlyByteBuf, TemplateOffer> CODEC = StreamCodec.of(
            (buffer, offer) -> {
                buffer.writeDouble(offer.price);
                buffer.writeUtf(offer.currency);
                buffer.writeUtf(offer.provider);
            }, buffer -> new TemplateOffer(buffer.readDouble(), buffer.readUtf(), buffer.readUtf()));

    public boolean free() {
        return price == 0;
    }

    public boolean available() {
        return free() || (Double.isFinite(price) && price > 0 && !currency.isBlank() && !provider.isBlank());
    }

    public String formattedPrice() {
        if (!Double.isFinite(price)) return "—";
        return BigDecimal.valueOf(price).stripTrailingZeros().toPlainString() + " " + currency;
    }
}
