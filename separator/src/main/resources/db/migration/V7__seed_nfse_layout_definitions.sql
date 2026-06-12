INSERT INTO nfse_layout_definition (name, namespace_patterns, root_tags, high_specificity_tags, medium_specificity_tags, contextual_tags, layout_threshold, enabled) VALUES
(
    'ABRASF',
    '["http://www.abrasf.org.br/nfse.xsd","abrasf.org.br/nfse"]',
    '["Nfse","CompNfse","ListaNfse","ConsultarNfseRpsEnvio","EnviarLoteRpsEnvio","EnviarLoteRpsSincronoEnvio"]',
    '["InfNfse","PrestadorServico","TomadorServico","Discriminacao","ValoresNfse"]',
    '["CodigoMunicipio","ItemListaServico","CodigoCnae","NumeroNfse"]',
    '["Competencia","DataEmissao","SeriePrestacao"]',
    NULL, true
),
(
    'ABRASF (e-govApps)',
    '["e-governeapps2.com.br"]',
    '["CompNfse","Nfse","tcCompNfse"]',
    '["InfNfse","PrestadorServico","TomadorServico","Discriminacao","Valores"]',
    '["CodigoMunicipio","ItemListaServico","CodigoCnae","Numero"]',
    '["Competencia","DataEmissao"]',
    NULL, true
),
(
    'NFS-e Nacional (SEFIN)',
    '["http://www.sped.fazenda.gov.br/nfse","nfsen","sped.fazenda.gov.br"]',
    '["NFSe","DPS","ConsultaNFSeEnvio","CancelNFSe"]',
    '["infNFSe","infDPS","prest","toma","serv","vServ"]',
    '["nNFSe","dhEmi","cMun","xMun","emit","valores", "DPS"]',
    '["CNPJ","CPF","xNome"]',
    NULL, true
),
(
    'IPM',
    '["ipm","http://www.ipm.inf.br","ipm.inf.br"]',
    '["nfse","nota","lote","rps"]',
    '["prestador","tomador","servico","itens"]',
    '["valor_total","codigo_servico","numero"]',
    '["data_emissao","municipio","deducoes"]',
    NULL, true
),
(
    'Betha Systems',
    '["betha","http://www.betha.com.br","betha.com.br"]',
    '["EnviarLoteRpsEnvio","ConsultarNfseEnvio","GerarNfseEnvio","CancelarNfseEnvio"]',
    '["lote_rps","inf_rps","prestador","lista_rps"]',
    '["valores","codigo_obra","discriminacao"]',
    '["data_emissao","serie","numero"]',
    NULL, true
),
(
    'São Paulo (ISS.SP)',
    '["http://www.prefeitura.sp.gov.br/nfe","sp.gov.br/nfe","prefeitura.sp.gov.br"]',
    '["NFe","RPS","NFeCollection","PedidoConsultaNFe","RetornoConsultaNFe"]',
    '["CPFCNPJTomador","InscricaoPrestador","CodigoServico"]',
    '["ValorServicos","AliquotaServicos","ISSRetido"]',
    '["DataEmissao","NumeroPedido","ChaveNFe"]',
    NULL, true
),
(
    'Rio de Janeiro (Nota Carioca)',
    '["http://notacarioca.rio.gov.br","notacarioca","notacarioca.rio.gov.br"]',
    '["ConsultarNfseRpsEnvio","CompNfse","EnviarLoteRpsEnvio","CancelarNfseEnvio"]',
    '["InscricaoMunicipalPrestador","CodigoVerificacao","OrigemCancelamento"]',
    '["CodigoAtividade","ValorDeducoes","NumeroNfse"]',
    '["Assinatura","DataEmissao"]',
    NULL, true
),
(
    'Belo Horizonte (BHISS)',
    '["http://bhiss.pbh.gov.br","bhiss","pbh.gov.br"]',
    '["ConsultarNfseRpsEnvio","GerarNfseEnvio","CancelarNfseEnvio","EnviarLoteRpsEnvio"]',
    '["InscricaoMunicipalPrestador","NumeroNfse","CodigoServicoPrestado"]',
    '["ValorIss","AliquotaServicos","BaseCalculo"]',
    '["DataCompetencia","Discriminacao"]',
    NULL, true
),
(
    'Brasília (DF)',
    '["http://nfe.fazenda.df.gov.br","fazenda.df.gov.br","df.gov.br/nfse"]',
    '["NFSe","ConsultarNFSeRpsEnvio","CancelarNFSe","EnviarLoteRps"]',
    '["InscricaoNFSe","PrestacaoServico","TomadorServico"]',
    '["BaseCalculo","AliquotaServico","ValorIss"]',
    '["DataEmissaoNF","NumeroNFSe"]',
    NULL, true
),
(
    'Uberlândia (MG)',
    '["http://www.uberlandia.mg.gov.br","uberlandia.mg.gov.br"]',
    '["ConsultarNfseRpsEnvio","EnviarLoteRpsEnvio","GerarNfseEnvio"]',
    '["InscricaoMunicipal","Discriminacao","ValoresNfse"]',
    '["ValorServicos","AliquotaServicos","CodigoServico"]',
    '["Competencia","DataEmissao"]',
    NULL, true
),
(
    'Florianópolis (SC)',
    '["http://www.pmf.sc.gov.br","pmf.sc.gov.br","e-nfs-e.pmf.sc"]',
    '["NFS-e","ConsultaNFS-e","CancelarNFS-e","EnvioLoteRPS"]',
    '["InscricaoMunicipalPrestador","NumeroNFS-e","CodigoVerificacao"]',
    '["ValorServicos","CodigoServico","BaseCalculo"]',
    '["DataEmissao","Discriminacao"]',
    NULL, true
),
(
    'Porto Alegre (RS / Procempa)',
    '["http://www.portoalegre.rs.gov.br","procempa","portoalegre.rs.gov.br"]',
    '["ConsultarNfseRpsEnvio","EnviarLoteRpsEnvio","GerarNfseEnvio","CancelarNfseEnvio"]',
    '["InscricaoMunicipalPrestador","CodigoServicoPrestado","NumeroNfse"]',
    '["ValorIss","Deducao","BaseCalculo"]',
    '["NumeroNota","Serie","DataEmissao"]',
    NULL, true
),
(
    'Americana (SP)',
    '["http://www.americana.sp.gov.br","americana.sp.gov.br"]',
    '["ConsultarNfseRpsEnvio","EnviarLoteRpsEnvio","CancelarNfseEnvio"]',
    '["PrestacaoServico","InscricaoMunicipal","Discriminacao"]',
    '["ValorServicos","CodigoServico","AliquotaIss"]',
    '["DataEmissao","Numero"]',
    NULL, true
),
(
    'Serra (ES)',
    NULL,
    '["nfdok","NewDataSet"]',
    '["NOTA_FISCAL","ITENS"]',
    '["DataEmissao","NumeroNota","NumeroRps","ClienteNomeRazaoSocial","ClienteCNPJCPF","ValorTotalNota","TimbreContribuinteLinha1", "CodigoAtividade"]',
    '["ImpostoRetido","Aliquota"]',
    NULL, true
),
(
    'Colombo (PR)',
    NULL,
    '["retorno"]',
    '["nfse","nf","prestador","tomador","itens","lista"]',
    '["numero_nfse","valor_total","valor_rps","valor_ir","cpfcnpj","codigo_item_lista_servico","aliquota_item_lista_servico"]',
    NULL,
    NULL, true
),
(
    'São Paulo (SP)',
    NULL,
    '["NFe","NFSe"]',
    '["ChaveNFe","ChaveRPS","CPFCNPJPrestador","CPFCNPJTomador","EnderecoTomador", "EnderecoPrestador"]',
    '["ValorServicos","CodigoServico","ISSRetido","AliquotaServicos"]',
    '["DataEmissao","Numero"]',
    NULL, true
);
