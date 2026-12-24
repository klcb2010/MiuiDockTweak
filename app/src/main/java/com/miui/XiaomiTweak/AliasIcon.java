package com.miui.XiaomiTweak;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.PorterDuff;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.Base64;

/** 长按菜单「备注名称」图标：内嵌铅笔图标，按标题文字颜色着色。 */
final class AliasIcon {

    private static final String PNG_B64 =
            "iVBORw0KGgoAAAANSUhEUgAAAMAAAADACAYAAABS3GwHAAAZFUlEQVR42u2daZCldXXGf3fpZaZnAQQSxaWMVQmU0aAISdRI" +
            "igSBODIDKqsCiSb6KTOgknxJ5VuMVQpoUqWJCAGCBCFhZphBCiNLBMIeQozlhgsMyCqyzkz3XfLhf07ec9++t/t9u+/SPf08" +
            "VV090/f27bf7nnP+zznPOecFQRAEQRAEQRAEQRAEQRAEQRAEQRAEQRAEQRAEQRAEQRAEQRAEQRAEQRAEQRAEQRAEQRAEQRCW" +
            "CipD+Bmr9Gfep1ADdgNN4AhgI/Be4NXAQUADeAb4DrATuBH4GTAB1O1xR7XAz9stBxCWkvG/BBwKfBo4BViTe047Z1ePAl8B" +
            "LrTvXW3OIwcQlqXxnwR8Fdjfvt40o48OEO2rbv++Bzgb+F5wgpE7QFXvq1DC+DcD15rxN4CWGXw9fIzZR90eawLTwFHAzfb5" +
            "FaNEygGEJY9x4Hlgi9GYZqA5NXvOL4CHgF1m/G8CDjcnmLHnNe2xJy1vuBtYb4+3RYGEpRz5zwUuMCOu2Oc6sAf4HHAJ8NPw" +
            "fZPAW4BPAqfaaVEJr/kU8AHgdqND3ejTUBygNoQ/4pjsaNmhYu/biyHyuxG37bGnzYgvAV62QDcR3u9HgWuM7hxndKlin9cC" +
            "JwL/CTxsTtDqcS0NOYAwbNR7GH/L3s/HjcbcDuwXHmsHijRuH7daxH9/cII2qXp0olGhH5jztOUAwqgj/3zG/4QZ7r2WDE93" +
            "MdzoEOMW6Z/u4QSbzJF6nQRyAGFoGJvH+HeZ8d8PrDPj7+ZElVx+OQncQRLINuScYLU5xp3Aj4xKteQAwqhpT9PsI9KeTWb8" +
            "a616M18RpRKS23Ez8meB93U5CTaGk2CKTCyTAwgDxzjwAqnOf1Go9niN/zEzUDf+BgurIE7YSeB0qB2qSu4Ed5gTjJuTyAEE" +
            "Bm0DHvkvCpHZS50/D8a/ZhHGn3eCeBJUgxOcAOwg6QVjdtLIAYSBcv7zSHX+POd/DDjZEt61fTD+6AS320mwIZw4DVJV6V3A" +
            "lfZ1nQDCQCP/5sD5I+35eaj29NP4PSeYzNGhBlm36CEk9fm2YfwR5AArC1HkynN+jI48TxKvHrBqzyCicNtOgjtJau/x9nOq" +
            "di2HAtcBv5QDCIOq9kTj9+jvTvBjUv2+PuDrmQBuAQ4D3kpWAt3PkuF75ABCvyJ/L5GLkPz6e3acReZb6a3S9uu6muZwZ9nP" +
            "boaT4MpB/lHUDr3yIv/mLsZfs8drgZ7MAJ8Fzic1xMXH+omW5QP/Yx9+ElWAXx/0H0UOsHKM/4UutKdlhv0ocA5Jia2F08Cd" +
            "4C/MCeoDspkqSVX+cTgV2sCBcgBhsRjPRf6owHqp80PAZaTuzp8F3l8zJ/hb4C/tdaoMro1+usu1ywGEReV4zzNb5GqZkT9O" +
            "1pG5P2mo5UTgEbKJrqo5wWfCSdDP3LESfs7rcl9/Tg4gLKb48BJJ5HLO7xze6/ybSKXO9aThlilzghNIjW+1QJP8JDjfToJ6" +
            "H3OCaeD1pCpQdIpdcgBhoZHfe3s+T6fIhXH9jWQi13RISNcB3yW1KTxijtQOPP2zOSdYLB3yscmPAgcER60AN8gBhLJ0wiN/" +
            "XuRy6lM1OnOvGVy+18Z7ch4itSk82uUk+GzICeqLNP4XgGOMpnllqkaaMts6jEgxjKNYGF61p5vIFR0E0maGe4Dv030IpWlf" +
            "fxT4d6NEryIrTzZIOsEe0qaHyUVc6zvINk3EytQVpH1CcgChUOSfS+Sq0bmwah3ZTO4P6T2Tu8qc4Dbgj8xI/RRpkTbC7TUn" +
            "GC+RD0Tj3wq8xuhVJZwK59hJ1pQDCEX+xrG3Jw6w160SVA2Ut0U2jvhtZo8jVsJJsMpygW8aJdo/ROmGOcEeUjvDpP3M9hy5" +
            "gRv/24Hrzfhn7HfwKtWHSd2iU+ZgcgChNO3xluangD+was9JdPbfrzYnuMMS424nQcu+vssi/fvMCZrhdbxt4hZzmHYB499J" +
            "2ie6N+QRdeDPSZrElDmY2qGFwpE/L3L59oYHgAfp3M7gxrvWHKPbSeCnQTPQoZvsNfwkqIecYC4n8Gs9Athukb8R6FmNVLL9" +
            "op1OGokU5n3vuk1yuVF6P/99ZuQ+ieVbHZqBy0+ZE3hOsKrHSTBlJ8FtZvAH5JzpuJATRDo0Fjj/jsD5qyHybwa+YPlJpGJy" +
            "AGEWvL3hXGZvb4gi131kY4yYUd5pJ8GGLk7wfrLB9DW5KpK//oTlBN8KdKjRJSdwJ6jnjP9XydYltoPxf5FsVWLMQ+QAQtfI" +
            "n5/kitsbYuSPRtyy6B4nsWIb9BTZdoYf0bmdwdG219hlTrAhlxPk6dBeUtl1uxn/NFmbhXP+vyPbNJGHHED4/4jYa5LLjf/J" +
            "EPnX9jAebz/2wfQNucfWhMT4hz2cwBPjR7s4QS3QoRfNAXYCv9Il8p9rkX+uqbPGoP+og4aW4/a/2pOP/JH23GNG25rjtTzp" +
            "fBn4OGnB7Wo6hahnyLSCbs4Uuf2bSXeCeS2z2y5eCDSpMgft6VU50nZoRf6OhNc5fzUY/5NGZ+6l2NIqd4AZe417SevMY0Kb" +
            "d4J1PSjKmBn54UZzXpdzvmrueur2e3whR9Fao3AA9QItn8i/uUfCuytn/I0Cxj9uhjdOEqOi8beC0R5oRv1OM/LxLq89bT/3" +
            "QUuKvx8ifTs4Wzfjb9jjrVEmVMoBlgftuYjuq0tOyhl/kffcqzZXGn/fQ6bEVnNJs29x9sQ4XyJ1nWAdaZjmWeCDZB2k8ed+" +
            "2px4TQmjH2gOoBNg6WKM3pNcPsyyyYx/XQnj90T0a1bxmSGVNr0ufz9pp381GOBBdlL4SZAPauOku8QcReoUdUdqh+rQeZZr" +
            "rGHA/T1ygOUP7+f3yJ83fhez7rEkslHwvfaem6/Z90/b/xtmxDcA7zFjdbrkEf5V5gTvsmuL7QsvkNobrg05QCuX8F5ojtoO" +
            "r70k/tCiQEsL84lcT+RoT5EtzV6frwNXmfHvIWtj8FzgVHv+XWQ7QWNuMGXf6wts15Ia7Y4idXW+NkR8N/7zjPOvZ2Hb5aQD" +
            "rLDIP5/ItdEi/0I4/zXG+afN6KPxnxGcbMIqP947FHOPeFOLHwJHmvEfYq8b6/yftN8jJrxtOYCQR1GRyxXeojw60p5/tu/f" +
            "m6M924HTQy7g1GU1nQts49ZoX2X+Emmp7utDDhGN/wI62xsWAglhK6za003k8sh/H5kyW5T21ALtaYZEeMwi/2l09uNXu5xI" +
            "nwC+FIyxmnteXj9wkWttHwxYd4ncxyN/t0muKHI9Fao9U4FHVwpE/jrwL2b8u+29cPqzw4y/YZG/Gz/3lofYOxQDZzP83xXk" +
            "LWTtDf2o9ogC7cOYb5JrlyW8dwfaUy1g/G7kV5vRzgQjj7SnQeckVrfX9S3Od5C6QI8N72mcMOsmcrHUHUBl0NHSnm7rCqPI" +
            "dbIZ/9qCtCdWkvIilxv7TuBMez3n/HMhjjfeGyhJVHpjtWctS6jOLwdY+pF/PpFrTYkoWCc1uH3McgY/CbwFeSep1LknVIeK" +
            "5idHkjo/DwyJcpzkutAo2sxyeiPkAMNHL5Erv66wTKkzj8PIVNgZc4KdxvlbBSN/TILfRrpZxcFkukM7cP4lKXLJAZYexkml" +
            "wyhyeTLpItfJLPxujF6NuYZsjncC2GaR35XfIgZat2s9ypznkC4JejeRq7Kc3hCVQYcb+fMb29xofUtz2cY2f10/Qfw0mQaO" +
            "tgT4YeBisu7PIk7ltOcoi/xxgN2d9Vz7Pebr518sNA+wzBGXPeVFriadIlcZ2uOReHdwhMngBK+E506R6QKUMP6tpNUlrvD6" +
            "z8kbP8vVAVQGHU61Z669PY+RTXIVUXh9Estf5xRSafIJ0gCLlzXHjf6Ml+DmY8H4e83wbg7VnmEkvFKCl3HkLzLJtYHO7Q1F" +
            "FF7n8lea8wD8hLSR4ZHgIPFaKvM4QIz8/0pqbJsJeaInvL66ZFjVHk2E7QORv1tX52Nk7Q1F6/xeunSRa5M5wyvAG8lanGvB" +
            "6CsFon/c2LYtJLxxK/SWIUd+VYGWufG/QGdvT+ySfJx0O6K7KT7M4u0NNVJj2wYz/HGyWwk9ERLrsotqjyD1BvnenrhhblmK" +
            "XHKA0SAvcnXb3hDbG4pEU4/8ddIwi0f+CbK+/n8z6jJBOeHMaY9vbGsGzu8J77IUueQAw4eLXF4lcbHJT4A4yVVU4Y2NbT7G" +
            "OB2S20kz3rNC3lE28l8XEt786pKLWKYilxxguIgi1wV03pNrzIx/E51LqyoljD9OctVCdWYrWUtzPZf0zmf8R9K5ojxy/vzS" +
            "qmUnchWNWMOgBCsh8udpj/fHe52/zOqSSHvGLOHdEGiPJ8I7SI1tsZ+/TOTfmjN+j/yfonOSa5SRX92gSxjd7snlpU6P/HFL" +
            "cxna4xH+CtK+Hef63tvjY4z+/zLGfySpzn8InQtyfZLr88xejrtPQg7QH86/hdkKb41U6izL+fMJ70lkQys+zuj9/K4HFKnM" +
            "jAXj30bW3hDHGJ2++bWWqSbJAVZY5J9vjPFJUqlzISJXjc5JLs8FVlnkjzO8RYzfy7JHWrXI78xCqPrkE95B3hFeDrDM0U3k" +
            "gtnbG+4uQSWiyPV1skmuSaM/4znjH6NYWTKKXNtJCm8j5GbdtjTv85FfDrA4459L5PJqT5zkKvI+RJHLOb/Tm9WkluQzAh0q" +
            "w/nfQafIld/bc1E4pdor6c2UA5SvaM0lcj0Wqj0LFbk2hgjvie9WUtPb3gVUe44iK3W6s3qp0/f2TIXIjxxAmCvhnUvk2mSc" +
            "fx3l6/xR5PIZ3knSusIP09nP3y5o/POJXBfQKXIhBxC6oYzI5Z2SixG59hjN2W6R359XttQ5n8iVn+SqyAGEbpH/+RAxo8gV" +
            "F9U65y9De1zkigmvR37f3tDI0Z4iCq9H/lczW+Q6L1R7fJKrtVLfXDlAb5QRucqMMfYSuXxj24QZf9k6fxGRy7c3rGGwY4xy" +
            "gH2I82+ht8gVE96Fily+nyeKXB+ic3vzfNSkqMh14Uqt9sgBykX++USup0gi1/2Ub2/Ii1wVMpHrBqM9fjvTopx/ISIXcgI5" +
            "wFxUwo2/m8gVOX+/RC5PePeS9fwU7epciMi1IpNeOUCxaBoj/1wi10ImubqJXN8IkX+yJOeXyCUH6AvmE7m8vWExnL+byLXN" +
            "OP9esr07Zfb2SOSSA/Qt4e0lcnm1p+zeniIi1+mBHjWRyCUHGDKKiFwbKbeusIjIdb1xfld4JXLJAUYS+ecTuTawsPvwzidy" +
            "nUE2MVamq1Milxxg0Sgqcr2fhZU6i4pcHvmLcn6JXHKAvnL+LXQXuXaRLa0alMhVNPJL5JID9DXyF5nkOjlX7enHJFde5Brk" +
            "JBdyAjnAXFTCjb+XyOXGvxiRaxXZwHovkavItUrkkgP0zfiLiFxe6lzsJFe8CfXp9nqTaJJLDjAClBG5ylZ7Yp3fI7SLXNvJ" +
            "llaVvSeXRC45QF8T3kGJXFea8Tu98VLnDov8fpvRskurJHLJARaNhYhcZYz/Kvt+pz2+uW0nnesKJXLJAUYS+YcpcjUD5z81" +
            "JMALmeGVyCUHWDBGJXKNBdrToFw/v0QuOUDfOf8WBity9VpX6LRnukRyLpFLDtCXyD8qkct7e8ouqpXIJQfoG4YpcsVJrh1k" +
            "N6GuU26YRSKXHKBvxj9skWt1SHg1ySUHGBmGLXLtts+x2qNJLjnASBPeYUxyOb2JK8pBIpccYEQYhsgVJ7n2kjW2nc7sjW1F" +
            "7sMrkWsJRtBhUJRBXPdc9+Rykes+Fi5yxXty+TCL35PL6VGZ3p657skVRS7n/DoBEnSPsIBhi1xu5BN03o3RI78muUSBRsL5" +
            "tzA8kcu7OmPk7+c9uSRyyQEKRf5RilxnMpx7ciEnkAPMRSXc+Iclcm0nE7nGyWZ4iyS8ErnkAH0z/lGIXDeQrS4pu7dHIpcc" +
            "oG8VpGGIXJ7YRpHrFGaXOosYv0QuOUDfri0vclWCMTnt6de6wmbg/Kfa88twfolccoC+VnteBs5mtsjl+/lPJpU617E4katK" +
            "JnJ5e4OXKhslOL9ErmWIYbwBqxZwTU5xHgTelEtqnwXea4+to/g9udz4rzbO77RnL9muztNClaZMb88RpFLnITnjj3X+deL8" +
            "C8LulXYCVC0y/6EZv0dRj8SrgLfmInN7ntfrNcnl9f5tZvyNQIckcokCjQRuJH9sn/N3R1wDXGaPv2gG26t1oMr8ItdWsmEW" +
            "3ZNLDrAkov9bgGPIBKI4AN60j4uBP7VEuT4H559L5LqedBNqP1k0ySUHGPn1NEnKa1Rz3YhquZPiH4CPWsI8keP8vbY3RJHr" +
            "9OAkuieXHGDkCfk0cKDx8XYwnKfN0J8LCaafCv8InENagVIPr1MhiVwbmC1y7bDI36J8qVMilxxgIPCe++OBN+ToyE3ApeYY" +
            "z9PZYt0GLgH+xAzUW6K/TlKIvd3BncBFrr2Un+GVyCUHGBi8cnJWMOxaMPC6OcJG4JkQ7TGD+7KdBLVAe+Ikl68rPM2+ZxyJ" +
            "XCseS0UHcOHrncDNOVpxD3C0fc2N8RhLQNcHGuL33/oecDidN6TL7+2JY4xFRa5tZBvb8tWei8K1VBT9+4oVowO0jZeP55LG" +
            "S8huITpj/PpmkhL8bKBDvpnhcPv3eKBD2+2183djLGL8WleoE2CgJ0DFjOcgkrp7IJ37O99ulCc2pdVJU2FHm3Hub8ZdCxWj" +
            "ln12hdfr/2XGGI8kG2NsBkfNi1xNmZJOgMUkvzMkkeogsjo/wLWkEceJXLSesWTzNtI9t54JCWk0/v8GPhhoUBHjl8ilJHio" +
            "cFpyds4Ip0nqrXPqdu7UaBj1+JZVdZ6ncz9PG/g1kqYwXfC0k8glBxh69N8D/J5RnWYwqv+wBHh1LieoBCeYNkO8xXKCXwQn" +
            "gNQmfTGpRPqSOVZlHtojkUsOMPTk96yc4QJcnuPdvXKXaTN0d4JfkpU+m2akXyFrm6h1MVaJXEqCh54Ee5fmIWStzR5xfwq8" +
            "DXglGGG1h/PE0+RlS4y3Avvl6FAV+DM7EWIbdRS5tpnx5yfPPkmq808Fp1TEVxK8aOebsQrN+lxUvcoi+XiJSNuw6HybJdTP" +
            "0tk71CT1Dn2MrIFOIpco0EiT3ymybkyPxrtJ3Zsxoa3M4USVXGK8BrjVqj/P5apC7UCHXrSP30aTXHKAESW/xwBvJqvvV4Eb" +
            "gYdIohYFDS4aZjM4wQfINIToJN5F+ltm/K8m2w8kkUsOMJTEt2p0xP9fC8nvYqNsKyTGp+ROAn/dL5F6iw4iq/O3mF3n1ySX" +
            "kuC+JsE+hH4YcDdZX06dJFy9m/4pq2PG948ltUYfEJy+Erh+O1zDZqM9cbWiKI+S4L46XQP4iDnHTKAW15Lq9ROLjLq+StFL" +
            "md8Ezg8G76dEK2f8W8jq/BK5dAL0/QRwjj4FPEDq+49lxR8Yb/+uUZiZktdaJRPIfLX5e0hC2NHAwYHnt0OS7cb/BYrvGBL2" +
            "gROgPoKc4xWr0LwhVFvcGA8lLaY6gdTWvI75bzdaCfz9Zfvaa0nDMGcCvxOe2wzRn5Acf8qMf40SXZ0Agz4BpoFvkNaeNHPJ" +
            "qfcFPUxaX/L9OSKyzwDstY8qScn9CEkRfk0w+mj444HafAf4HGnLhFd7KqI8K+cEGKYDVO2XOQK4PXf6VOnc+jAG/Iw0Hvm9" +
            "kJBWg/G+Yt9zoJ0YZwO/H6pJeWMeC3/QG0k7gm6yU2NtyAkEUaCB0Z8WaWzRV417X84dwO+GxHPGKNINwHHAjyxC7zXDB/hN" +
            "kop8BvDGkKxOk4leteAwDwPXkFTmh+xrkxS/kYYgCrTgE8DbHg4G/ous9l4jCVW/AXwC+Btmrxb8CWm+938teT7WktpjycSy" +
            "2DTXDtG+SZoe+yeL9s/YtawOCbmgE2DgqFnk3kA29OJtxFeRhKrPmLP8FVnrwoxF9+vseSdb5HdMB0euBfrzOKmf/wrS7ZJ8" +
            "/YmojjCyHKAJfJvUdRmV13eRtjyvJzXAnQ/8tTlnNdAnR2yaaxudctxlRr/VnACL9nXUwqwTYEQOsMYSzWOt+uPC0xhpmmsD" +
            "2T1/W6T53h2kDRGNQIfiwtpKOL2es1zhUtIQje/4nAzRXkquHGBkFMgrMWeTzQB4RP8qqSmuSVbC/JDlCrE/KHaLujE/SNr/" +
            "83Xgx+G0maSz9CnjF0Z6AtStonMfWVvxmCW1x9rH2aSxyLjiJCap7qgvk9oaLrXk1sccJ3LJsKATYMmcAA2L6vsxe8zwm6R2" +
            "aI/y3nPvFMmv72GL9FeTGuYgK2G2ZfjCUj4BpoA7STe1aHRJbONtiOIG6Aapnflyyx2etcdXh2jfHsHvI+gEKIXjSaXL2Pfj" +
            "NKcdDN+v5QmSYHU5qWHON75NdYn2alsQlrwDfJzOO7V4Fcj7cjzi32vcfhtZCXMqUKLWCE8xQRRoUUdYNRh/OzjeL0kjiZeR" +
            "NAK/I/s4GkEU9hEK9LAluo3w8x4iCVbXklagYNzed3c2UGQX9pET4N3A35NaGu4i1f5vIJUwa12S2raojTCsE0AQBEEQBEEQ" +
            "BEEQBEEQBEEQBEEQBEEQBEEQBEEQBEEQBEEQBEEQBEEQBEEQBEEQBEEQBEEQhKWD/wOZP66GRYEhIwAAAABJRU5ErkJggg==";

    private static Bitmap sBitmap;

    private AliasIcon() {
    }

    static Drawable create(Context ctx, int color) {
        try {
            Bitmap bmp = sBitmap;
            if (bmp == null) {
                byte[] data = Base64.decode(PNG_B64, Base64.DEFAULT);
                bmp = BitmapFactory.decodeByteArray(data, 0, data.length);
                if (bmp == null) {
                    return null;
                }
                bmp.setDensity(ctx.getResources().getDisplayMetrics().densityDpi);
                sBitmap = bmp;
            }
            BitmapDrawable d = new BitmapDrawable(ctx.getResources(), bmp);
            d.setColorFilter(color, PorterDuff.Mode.SRC_IN);
            return d;
        } catch (Throwable t) {
            android.util.Log.e("MiuiDockTweak", "AliasIcon create failed", t);
            return null;
        }
    }
}
