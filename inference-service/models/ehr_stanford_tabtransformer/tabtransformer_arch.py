"""PyTorch TabTransformer Architecture matching Stanford-ARMD training definition."""

import torch
import torch.nn as nn


class MultiHeadSelfAttention(nn.Module):
    def __init__(self, embed_dim: int, num_heads: int, dropout: float = 0.1):
        super().__init__()
        self.attn = nn.MultiheadAttention(embed_dim, num_heads, dropout=dropout, batch_first=True)
        self.norm = nn.LayerNorm(embed_dim)
        self.dropout = nn.Dropout(dropout)

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        attn_out, _ = self.attn(x, x, x)
        return self.norm(x + self.dropout(attn_out))


class TransformerBlock(nn.Module):
    def __init__(self, embed_dim: int, num_heads: int, ff_dim: int, dropout: float = 0.1):
        super().__init__()
        self.attn = MultiHeadSelfAttention(embed_dim, num_heads, dropout)
        self.ff = nn.Sequential(
            nn.Linear(embed_dim, ff_dim),
            nn.GELU(),
            nn.Dropout(dropout),
            nn.Linear(ff_dim, embed_dim),
        )
        self.norm = nn.LayerNorm(embed_dim)
        self.dropout = nn.Dropout(dropout)

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        x = self.attn(x)
        return self.norm(x + self.dropout(self.ff(x)))


class AMRTabTransformer(nn.Module):
    def __init__(
        self,
        cat_cardinalities: dict,
        cat_embed_dims: dict,
        n_cont: int,
        n_bin: int,
        attn_embed_dim: int = 64,
        num_heads: int = 8,
        num_transformer_layers: int = 4,
        ff_dim: int = 256,
        mlp_hidden_dims: tuple = (512, 256, 128),
        dropout: float = 0.2,
    ):
        super().__init__()
        self.cat_feature_names = list(cat_cardinalities.keys())
        self.embeddings = nn.ModuleList([
            nn.Sequential(
                nn.Embedding(card, cat_embed_dims[feat]),
                nn.Linear(cat_embed_dims[feat], attn_embed_dim),
            )
            for feat, card in cat_cardinalities.items()
        ])
        self.transformer_layers = nn.Sequential(*[
            TransformerBlock(attn_embed_dim, num_heads, ff_dim, dropout)
            for _ in range(num_transformer_layers)
        ])
        self.cont_bn = nn.BatchNorm1d(n_cont)
        self.cont_proj = nn.Sequential(
            nn.Linear(n_cont, 128),
            nn.GELU(),
            nn.Dropout(dropout),
            nn.Linear(128, 128),
        )
        self.bin_proj = nn.Sequential(
            nn.Linear(n_bin, 64) if n_bin > 0 else nn.Identity(),
            nn.GELU() if n_bin > 0 else nn.Identity(),
        )
        self.n_bin = n_bin
        wide_in = n_cont + n_bin
        self.wide_proj = nn.Linear(wide_in, 64)
        n_cat = len(cat_cardinalities) * attn_embed_dim
        n_deep = 128 + (64 if n_bin > 0 else 0)
        n_wide = 64
        total = n_cat + n_deep + n_wide

        mlp_layers = []
        in_dim = total
        for hidden in mlp_hidden_dims:
            mlp_layers += [
                nn.Linear(in_dim, hidden),
                nn.BatchNorm1d(hidden),
                nn.GELU(),
                nn.Dropout(dropout),
            ]
            in_dim = hidden
        mlp_layers += [nn.Linear(in_dim, 1)]
        self.mlp = nn.Sequential(*mlp_layers)

    def forward(self, x_cat: torch.Tensor, x_cont: torch.Tensor, x_bin: torch.Tensor) -> torch.Tensor:
        cat_embeds = [emb(x_cat[:, i]) for i, emb in enumerate(self.embeddings)]
        cat_seq = torch.stack(cat_embeds, dim=1)
        cat_seq = self.transformer_layers(cat_seq)
        cat_flat = cat_seq.flatten(1)

        # Handle batch norm for batch_size=1 at inference time
        if x_cont.shape[0] == 1 and self.training:
            x_cont_bn = x_cont
        else:
            x_cont_bn = self.cont_bn(x_cont)

        cont_out = self.cont_proj(x_cont_bn)
        if self.n_bin > 0:
            bin_out = self.bin_proj(x_bin)
            deep_out = torch.cat([cont_out, bin_out], dim=1)
        else:
            deep_out = cont_out

        wide_in = torch.cat([x_cont_bn, x_bin], dim=1)
        wide_out = self.wide_proj(wide_in)
        fused = torch.cat([cat_flat, deep_out, wide_out], dim=1)
        out = self.mlp(fused)
        return out.squeeze(1)
